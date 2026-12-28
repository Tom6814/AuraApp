import NativeAuraHost from '../specs/NativeAuraHost';

export type Effect = 'read' | 'write' | 'sensitive';

export interface ActionSpec {
  name: string;
  description: string;
  effect: Effect;
  /** Parameter name to description; a trailing `?` marks it optional. */
  params: Record<string, string>;
}

type Args = Record<string, unknown>;
type Handler = (args: any) => unknown;
type Listener = (payload: any) => void;

export class ActionError extends Error {
  constructor(readonly code: string, message: string) {
    super(message);
  }
}

const scripted = new Map<string, {spec: ActionSpec; handler: Handler}>();
const listeners = new Map<string, Set<Listener>>();
let native: Map<string, ActionSpec> | null = null;

function nativeActions(): Map<string, ActionSpec> {
  native ??= new Map((JSON.parse(NativeAuraHost.describe()) as ActionSpec[]).map(spec => [spec.name, spec]));
  return native;
}

export function registerAction(spec: ActionSpec, handler: Handler): () => void {
  if (scripted.has(spec.name) || nativeActions().has(spec.name)) {
    throw new ActionError('duplicate_action', `动作 ${spec.name} 已经存在`);
  }
  scripted.set(spec.name, {spec, handler});
  return () => {
    scripted.delete(spec.name);
  };
}

export function describeActions(): ActionSpec[] {
  return [...nativeActions().values(), ...[...scripted.values()].map(action => action.spec)].sort((a, b) =>
    a.name.localeCompare(b.name),
  );
}

export function findAction(name: string): ActionSpec | undefined {
  return scripted.get(name)?.spec ?? nativeActions().get(name);
}

/** Runs an action, wherever it is implemented. */
export async function call<T = unknown>(name: string, args: Args = {}): Promise<T> {
  const action = scripted.get(name);
  if (action) {
    const missing = Object.keys(action.spec.params).find(key => !key.endsWith('?') && args[key] == null);
    if (missing) throw new ActionError('missing_argument', `${name} 缺少参数 ${missing}`);
    return (await action.handler(args)) as T;
  }
  try {
    return JSON.parse(await NativeAuraHost.invoke(name, JSON.stringify(args))).value as T;
  } catch (error) {
    const {code, message} = error as {code?: string; message?: string};
    throw new ActionError(code ?? 'failed', message ?? String(error));
  }
}

export function on(event: string, listener: Listener): () => void {
  const group = listeners.get(event) ?? new Set();
  listeners.set(event, group);
  group.add(listener);
  return () => {
    group.delete(listener);
  };
}

/** One failing listener must not keep the others from hearing the event. */
export function emit(event: string, payload: unknown = {}): void {
  for (const listener of [...(listeners.get(event) ?? [])]) {
    try {
      listener(payload);
    } catch (error) {
      if (event !== 'error') emit('error', {source: `event ${event}`, error});
    }
  }
}

export function connectNativeEvents(): void {
  NativeAuraHost.onAuraEvent(({name, payload}) => emit(name, JSON.parse(payload)));
}
