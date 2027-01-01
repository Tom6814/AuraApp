import {call, emit, findAction, on} from './actions';
import {record} from './journal';
import {readJson, writeJson} from './storage';

export interface Aura {
  /** Runs any action. See `aura.call('actions.list')` for all of them. */
  call<T = any>(name: string, args?: Record<string, unknown>): Promise<T>;
  /** Listens to an event; returns a function that stops listening. */
  on(event: string, listener: (payload: any) => void): () => void;
  /** Sends an event to listeners in this runtime. */
  emit(event: string, payload?: unknown): void;
  /** Opens a page, e.g. `open('detail', {comic})`. */
  open(page: string, params?: Record<string, unknown>): void;
  back(): void;
  toast(text: string): void;
  log(message: unknown): void;
  storage: {
    get<T>(key: string, fallback: T): Promise<T>;
    set(key: string, value: unknown): Promise<void>;
  };
}

export interface AuraScope {
  owner: string;
  /** Whose stored data it sees. Changed built-in modules keep using the app's. */
  data?: string;
  /** Domains of sensitive actions this owner may use; undefined means all. */
  permissions?: string[];
  /** Receives actions that would change something instead of running them. */
  intercept?: (name: string, args: Record<string, unknown>) => void;
  /** Keeps the owner's listeners so they can be removed with it. */
  track?: (stop: () => void) => void;
}

/** Storage keys allow few characters, and owners contain others. */
const storageKey = (owner: string, key: string) => `data.${owner}.${key}`.replace(/[^A-Za-z0-9._-]/g, '_');

export function createAura(scope: AuraScope): Aura {
  const run = async (name: string, args: Record<string, unknown> = {}) => {
    const spec = findAction(name);
    if (!spec) throw new Error(`没有名为 ${name} 的动作`);
    if (scope.intercept && spec.effect !== 'read') {
      scope.intercept(name, args);
      return null;
    }
    const domain = name.split('.')[0];
    if (spec.effect === 'sensitive' && scope.permissions && !scope.permissions.includes(domain)) {
      throw new Error(`${scope.owner} 没有声明 ${domain} 权限，不能使用 ${name}`);
    }
    return call(name, args);
  };
  const quietly = (name: string, args: Record<string, unknown> = {}) => {
    run(name, args).catch(error => record(scope.owner, error));
  };
  return {
    call: run as Aura['call'],
    on(event, listener) {
      const stop = on(event, payload => {
        try {
          Promise.resolve(listener(payload)).catch(error => record(scope.owner, error));
        } catch (error) {
          record(scope.owner, error);
        }
      });
      scope.track?.(stop);
      return stop;
    },
    emit,
    open: (page, params) => quietly('nav.open', {page, params}),
    back: () => quietly('nav.back'),
    toast: text => quietly('ui.toast', {text}),
    log: message => record(scope.owner, typeof message === 'string' ? message : JSON.stringify(message), 'log'),
    storage: {
      get: (key, fallback) => readJson(storageKey(scope.data ?? scope.owner, key), fallback),
      set: async (key, value) => {
        if (scope.intercept) scope.intercept('storage.set', {key});
        else await writeJson(storageKey(scope.data ?? scope.owner, key), value);
      },
    },
  };
}
