import type {ComponentType} from 'react';
import {factoryModules} from '../generated/modules';
import {emit} from './actions';
import {messageOf, record} from './journal';
import {compile, createRequire} from './runtime';
import {readJson, writeJson} from './storage';
import {createStore} from './store';

export interface ModuleVersion {
  id: number;
  source: string;
  note: string;
  author: 'ai' | 'user';
  at: number;
}

interface ModuleHistory {
  active: number | null;
  versions: ModuleVersion[];
  /** Why the last active version was switched off, if it failed. */
  broken?: string;
}

export interface PluginModule {
  owner: string;
  component: ComponentType<any>;
  title?: string;
  icon?: string;
}

export interface Resolved {
  /** Changes whenever a different implementation takes over. */
  key: string;
  origin: 'preview' | 'version' | 'plugin' | 'factory';
  component: ComponentType<any>;
}

export interface ModuleInfo {
  id: string;
  title: string;
  icon?: string;
  origin: Resolved['origin'] | 'missing';
  versions: ModuleVersion[];
  active: number | null;
  broken?: string;
}

const MAX_VERSIONS = 30;
const ID = /^[a-z][a-z0-9-]*\/[a-z0-9][a-z0-9.-]*$/;

const histories = createStore<Record<string, ModuleHistory>>({});
const fromPlugins = createStore<Record<string, PluginModule[]>>({});
const previews = createStore<Record<string, ComponentType<any>>>({});
/** Implementations that crashed since launch, by resolved key. */
const failed = createStore<Record<string, true>>({});
const compiled = new Map<string, ComponentType<any>>();

/** Bumped by every change above; what `Slot` listens to. */
export const moduleRevision = createStore(0);
[histories, fromPlugins, previews, failed].forEach(store => store.subscribe(() => moduleRevision.set(n => n + 1)));

let suspended = false;
let makeSdk: (owner: string) => object = () => {
  throw new Error('SDK 尚未就绪');
};
let slotFor: (id: string) => ComponentType<any> = () => {
  throw new Error('SDK 尚未就绪');
};

/** Breaks the import cycle: the SDK renders modules and modules import the SDK. */
export function connectSdk(sdk: typeof makeSdk, slot: typeof slotFor): void {
  makeSdk = sdk;
  slotFor = slot;
}

/** A component that shows whichever version of `id` is in effect. */
export const slotLoader = (id: string): ComponentType<any> => slotFor(id);

export function build(id: string, source: string, sdk: object = makeSdk(`module:${id}`)): ComponentType<any> {
  const component = compile(source, id)(createRequire(sdk, slotFor)).default;
  if (typeof component !== 'function' && typeof component !== 'object') {
    throw new Error('模块要用 export default 导出一个组件');
  }
  return component as ComponentType<any>;
}

function versionComponent(id: string, version: ModuleVersion): ComponentType<any> {
  const key = `${id}@${version.id}`;
  let component = compiled.get(key);
  if (!component) {
    component = build(id, version.source);
    compiled.set(key, component);
  }
  return component;
}

/** Picks the implementation to show: preview, saved version, newest plugin, then the original. */
export function resolve(id: string): Resolved | null {
  const down = failed.get();
  const preview = previews.get()[id];
  if (preview && !down[`${id}@preview`]) return {key: `${id}@preview`, origin: 'preview', component: preview};

  const history = histories.get()[id];
  const version = history?.versions.find(item => item.id === history.active);
  if (version && !suspended && !down[`${id}@${version.id}`]) {
    try {
      return {key: `${id}@${version.id}`, origin: 'version', component: versionComponent(id, version)};
    } catch (error) {
      // Reporting changes stores, which is not allowed while rendering.
      setTimeout(() => reportFailure(id, `${id}@${version.id}`, error), 0);
    }
  }
  for (const plugin of [...(fromPlugins.get()[id] ?? [])].reverse()) {
    const key = `${id}@plugin:${plugin.owner}`;
    if (!down[key]) return {key, origin: 'plugin', component: plugin.component};
  }
  const factory = factoryModules[id];
  return factory ? {key: `${id}@factory`, origin: 'factory', component: factory.load()} : null;
}

/** Called when an implementation crashes. Saved versions are switched off for good, not just until restart. */
export function reportFailure(id: string, key: string, error: unknown): void {
  record(id, error);
  if (key.endsWith('@factory') || failed.get()[key]) return;
  failed.set(all => ({...all, [key]: true}));
  const history = histories.get()[id];
  if (history && key === `${id}@${history.active}`) {
    void saveHistory(id, {...history, active: null, broken: messageOf(error)});
  }
  emit('module.failed', {id, title: titleOf(id), message: messageOf(error)});
}

export function titleOf(id: string): string {
  const plugin = fromPlugins.get()[id]?.at(-1);
  return factoryModules[id]?.title ?? plugin?.title ?? histories.get()[id]?.versions.at(-1)?.note ?? id;
}

export function describeModule(id: string): ModuleInfo {
  const history = histories.get()[id];
  return {
    id,
    title: titleOf(id),
    icon: fromPlugins.get()[id]?.at(-1)?.icon,
    origin: resolve(id)?.origin ?? 'missing',
    versions: history?.versions ?? [],
    active: history?.active ?? null,
    broken: history?.broken,
  };
}

export function listModules(): ModuleInfo[] {
  const ids = new Set([
    ...Object.keys(factoryModules),
    ...Object.keys(fromPlugins.get()),
    ...Object.keys(histories.get()),
  ]);
  return [...ids].sort().map(describeModule);
}

/** The source now in effect, so that edits build on what the user sees. Plugin modules have none here. */
export function sourceOf(id: string): string | null {
  const history = histories.get()[id];
  return history?.versions.find(item => item.id === history.active)?.source ?? factoryModules[id]?.source ?? null;
}

export function checkModuleId(id: string): void {
  if (!ID.test(id)) throw new Error('模块 id 要写成 类别/名字，只用小写字母、数字、点和横线');
}

function saveHistory(id: string, history: ModuleHistory | null): Promise<void> {
  histories.set(all => {
    const next = {...all};
    if (history) next[id] = history;
    else delete next[id];
    return next;
  });
  return writeJson('modules', histories.get());
}

export async function commit(id: string, source: string, note: string, author: ModuleVersion['author']): Promise<number> {
  checkModuleId(id);
  build(id, source);
  const old = histories.get()[id] ?? {active: null, versions: []};
  const version = {id: (old.versions.at(-1)?.id ?? 0) + 1, source, note, author, at: Date.now()};
  setPreview(id, null);
  await saveHistory(id, {active: version.id, versions: [...old.versions, version].slice(-MAX_VERSIONS)});
  return version.id;
}

/** Switches to a saved version, or to the original with `null`. Versions themselves are kept. */
export async function activate(id: string, version: number | null): Promise<void> {
  const history = histories.get()[id];
  if (!history) return;
  if (version !== null && !history.versions.some(item => item.id === version)) throw new Error(`没有版本 ${version}`);
  failed.set(all => {
    const next = {...all};
    delete next[`${id}@${version}`];
    return next;
  });
  await saveHistory(id, {active: version, versions: history.versions});
}

export async function restoreAll(): Promise<void> {
  previews.set({});
  const next = Object.fromEntries(
    Object.entries(histories.get()).map(([id, history]) => [id, {active: null, versions: history.versions}]),
  );
  histories.set(next);
  await writeJson('modules', next);
}

export function setPreview(id: string, component: ComponentType<any> | null): void {
  failed.set(all => {
    const next = {...all};
    delete next[`${id}@preview`];
    return next;
  });
  previews.set(all => {
    const next = {...all};
    if (component) next[id] = component;
    else delete next[id];
    return next;
  });
}

export function addPluginModule(id: string, module: PluginModule): () => void {
  checkModuleId(id);
  fromPlugins.set(all => ({...all, [id]: [...(all[id] ?? []), module]}));
  return () => {
    fromPlugins.set(all => {
      const rest = (all[id] ?? []).filter(item => item !== module);
      const next = {...all, [id]: rest};
      if (rest.length === 0) delete next[id];
      return next;
    });
    failed.set(all => {
      const next = {...all};
      delete next[`${id}@plugin:${module.owner}`];
      return next;
    });
  };
}

/** `suspend` keeps saved versions listed but shows the originals, for safe mode. */
export async function loadModules(suspend = false): Promise<void> {
  suspended = suspend;
  histories.set(await readJson('modules', {}));
}
