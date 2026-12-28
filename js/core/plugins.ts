import type {ComponentType} from 'react';
import {type ActionSpec, call, emit, on, registerAction} from './actions';
import {addToArea} from './areas';
import {type Aura, createAura} from './aura';
import {messageOf, record} from './journal';
import {addPluginModule, slotLoader} from './modules';
import {compile, createRequire} from './runtime';
import {readJson, writeJson} from './storage';
import {createStore} from './store';
import type {ChapterDetail, Comic, ComicDetail, Comment, HomeSection, Novel, NovelChapter, NovelDetail, Paged} from './types';

export const PLUGIN_FORMAT = 'aura.plugin/v2';

export interface PluginManifest {
  format: typeof PLUGIN_FORMAT;
  id: string;
  name: string;
  version: string;
  description: string;
  author?: string;
  /** Domains of sensitive actions it uses, e.g. `ai`, `accounts`, `comments`. */
  permissions: string[];
  /** TSX source exporting `activate(aura)`. */
  main: string;
}

export interface SourceImplementation {
  home?(): Promise<{sections: HomeSection[]}>;
  search?(args: {query: string; page: number}): Promise<Paged<Comic>>;
  comic?(args: {id: string}): Promise<ComicDetail>;
  comments?(args: {id: string; page: number}): Promise<Paged<Comment>>;
  chapter?(args: {id: string}): Promise<ChapterDetail>;
  novels?(args: {page: number}): Promise<Paged<Novel>>;
  searchNovels?(args: {query: string; page: number}): Promise<Paged<Novel>>;
  novel?(args: {id: string}): Promise<NovelDetail>;
  novelChapter?(args: {id: string; language: string}): Promise<NovelChapter>;
  signIn?(args: {username: string; password: string}): Promise<string>;
  favorites?(args: {page: number}): Promise<Paged<Comic>>;
  setFavorite?(args: {id: string; favorite: boolean}): Promise<void>;
  postComment?(args: {id: string; content: string; replyTo: string | null}): Promise<void>;
}

export interface PluginAura extends Aura {
  readonly id: string;
  /** Adds a module or replaces a built-in one. A `page/…` module becomes a page. */
  module(id: string, component: ComponentType<any>, info?: {title?: string; icon?: string}): void;
  /** Adds a component to a shared area next to other plugins. */
  area(name: string, id: string, component: ComponentType<any>): void;
  /** Adds an action that the UI, other plugins and AI can call. The name starts with the plugin id. */
  action(spec: ActionSpec, handler: (args: any) => unknown): void;
  /** Adds a comic or novel source that works like the built-in ones. */
  source(info: {id: string; title: string; features?: Record<string, boolean>}, implementation: SourceImplementation): Promise<void>;
}

export interface InstalledPlugin {
  manifest: PluginManifest;
  enabled: boolean;
  /** Earlier versions, newest first, for going back after an update. */
  previous: PluginManifest[];
}

export interface PluginState extends InstalledPlugin {
  running: boolean;
  error?: string;
}

const ID = /^[a-z][a-z0-9-]{1,40}$/;

export const plugins = createStore<Record<string, PluginState>>({});
const cleanups = new Map<string, (() => void)[]>();
const sources = new Map<string, {owner: string; implementation: SourceImplementation}>();

export function parseManifest(input: unknown): PluginManifest {
  const value = (typeof input === 'string' ? JSON.parse(input) : input) as Record<string, unknown>;
  if (value?.format !== PLUGIN_FORMAT) throw new Error(`这不是 Aura 插件：format 应为 ${PLUGIN_FORMAT}`);
  const text = (key: string, fallback?: string) => {
    const field = value[key] ?? fallback;
    if (typeof field !== 'string' || (fallback === undefined && !field.trim())) throw new Error(`插件缺少 ${key}`);
    return field;
  };
  const id = text('id');
  if (!ID.test(id)) throw new Error('插件 id 只能用小写字母、数字和横线，并以字母开头');
  const permissions = value.permissions ?? [];
  if (!Array.isArray(permissions) || permissions.some(item => typeof item !== 'string')) throw new Error('permissions 要写成字符串数组');
  return {
    format: PLUGIN_FORMAT, id, name: text('name'), version: text('version', '1.0.0'), description: text('description', ''),
    author: typeof value.author === 'string' ? value.author : undefined, permissions, main: text('main'),
  };
}

interface Backend {
  module: typeof addPluginModule;
  area: typeof addToArea;
  action: typeof registerAction;
  source(owner: string, info: {id: string; title: string; features?: Record<string, boolean>}, implementation: SourceImplementation): Promise<() => void>;
}

const live: Backend = {
  module: addPluginModule,
  area: addToArea,
  action: registerAction,
  async source(owner, info, implementation) {
    sources.set(info.id, {owner, implementation});
    await call('sources.register', {...info, owner});
    return () => {
      sources.delete(info.id);
      call('sources.unregister', {id: info.id}).catch(error => record(owner, error));
    };
  },
};

async function run(manifest: PluginManifest, backend: Backend, intercept?: (name: string, args: Record<string, unknown>) => void): Promise<(() => void)[]> {
  const {id} = manifest;
  const undo: (() => void)[] = [];
  const base = createAura({owner: id, permissions: manifest.permissions, intercept, track: stop => undo.push(stop)});
  const aura: PluginAura = {
    ...base,
    id,
    module: (moduleId, component, info) => undo.push(backend.module(moduleId, {owner: id, component, ...info})),
    area: (name, itemId, component) => undo.push(backend.area(name, {owner: id, id: itemId, component})),
    action: (spec, handler) => {
      if (!spec.name.startsWith(`${id}.`)) throw new Error(`插件动作的名字要以 ${id}. 开头`);
      undo.push(backend.action(spec, handler));
    },
    source: async (info, implementation) => {
      undo.push(await backend.source(id, info, implementation));
    },
  };
  try {
    const {createSdk} = require('../sdk/create') as typeof import('../sdk/create');
    const {activate} = compile(manifest.main, `plugin:${id}`)(createRequire(createSdk(base), slotLoader));
    if (typeof activate !== 'function') throw new Error('插件要导出 activate(aura) 函数');
    const stop = await activate(aura);
    if (typeof stop === 'function') undo.push(stop);
    return undo;
  } catch (error) {
    undo.reverse().forEach(step => step());
    throw error;
  }
}

function update(id: string, change: Partial<PluginState>): void {
  plugins.set(all => ({...all, [id]: {...all[id], ...change}}));
}

async function start(id: string): Promise<void> {
  const plugin = plugins.get()[id];
  if (!plugin || plugin.running) return;
  try {
    cleanups.set(id, await run(plugin.manifest, live));
    update(id, {running: true, error: undefined});
  } catch (error) {
    record(id, error);
    update(id, {running: false, error: messageOf(error)});
    throw error;
  }
}

function stop(id: string): void {
  for (const step of (cleanups.get(id) ?? []).reverse()) {
    try {
      step();
    } catch (error) {
      record(id, error);
    }
  }
  cleanups.delete(id);
  if (plugins.get()[id]) update(id, {running: false});
}

function save(): Promise<void> {
  const installed: InstalledPlugin[] = Object.values(plugins.get()).map(({manifest, enabled, previous}) => ({manifest, enabled, previous}));
  return writeJson('plugins', installed);
}

/** Installs or updates. If the new version cannot start, the old one comes back. */
export async function installPlugin(manifest: PluginManifest): Promise<void> {
  const {id} = manifest;
  const old = plugins.get()[id];
  stop(id);
  const previous = old ? [old.manifest, ...old.previous].slice(0, 5) : [];
  update(id, {manifest, enabled: true, previous, running: false, error: undefined});
  try {
    await start(id);
  } catch (error) {
    if (old) {
      plugins.set(all => ({...all, [id]: {...old, running: false}}));
      if (old.enabled) await start(id).catch(() => {});
    } else {
      plugins.set(({[id]: _removed, ...rest}) => rest);
    }
    throw error;
  }
  await save();
}

export async function setPluginEnabled(id: string, enabled: boolean): Promise<void> {
  if (!plugins.get()[id]) throw new Error('没有安装这个插件');
  if (enabled) await start(id);
  else stop(id);
  update(id, {enabled});
  await save();
}

export async function rollbackPlugin(id: string): Promise<void> {
  const plugin = plugins.get()[id];
  const target = plugin?.previous[0];
  if (!target) throw new Error('没有更早的版本');
  await installPlugin(target);
  update(id, {previous: plugin.previous.slice(1)});
  await save();
}

export async function removePlugin(id: string): Promise<void> {
  stop(id);
  plugins.set(({[id]: _removed, ...rest}) => rest);
  await save();
  const keys = await call<string[]>('storage.keys', {prefix: `data.${id}.`});
  for (const key of keys) await writeJson(key, undefined);
}

export interface PluginTrial {
  ok: boolean;
  error?: string;
  registered: string[];
  intercepted: string[];
}

/** Starts a plugin against a stand-in registry, so mistakes show before anything is installed. */
export async function tryPlugin(manifest: PluginManifest): Promise<PluginTrial> {
  const registered: string[] = [];
  const intercepted: string[] = [];
  const note = (text: string) => {
    registered.push(text);
    return () => {};
  };
  try {
    const undo = await run(
      manifest,
      {
        module: id => note(`模块 ${id}`),
        area: (name, item) => note(`区域 ${name}：${item.id}`),
        action: spec => note(`动作 ${spec.name}`),
        source: async (_owner, info, implementation) => note(`数据源 ${info.id}：${Object.keys(implementation).join('、')}`),
      },
      name => intercepted.push(name),
    );
    undo.reverse().forEach(step => step());
    if (!registered.length) return {ok: false, error: '插件启动了，但没有登记任何内容', registered, intercepted};
    return {ok: true, registered, intercepted};
  } catch (error) {
    return {ok: false, error: messageOf(error), registered, intercepted};
  }
}

function answerSourceRequests(): void {
  on('source.request', async ({id, source, method, args}) => {
    let reply: Record<string, unknown>;
    try {
      const entry = sources.get(source);
      const handler = entry?.implementation[method as keyof SourceImplementation] as ((args: unknown) => unknown) | undefined;
      if (!handler) throw new Error(`这个数据源不支持 ${method}`);
      reply = {id, value: await handler.call(entry!.implementation, args)};
    } catch (error) {
      record(source, error);
      reply = {id, error: messageOf(error)};
    }
    call('sources.respond', reply).catch(error => record(source, error));
  });
}

export async function loadPlugins(safeMode: boolean): Promise<void> {
  answerSourceRequests();
  const installed = await readJson<InstalledPlugin[]>('plugins', []);
  plugins.set(Object.fromEntries(installed.map(plugin => [plugin.manifest.id, {...plugin, running: false}])));
  if (safeMode) return;
  for (const plugin of installed) {
    if (plugin.enabled) await start(plugin.manifest.id).catch(() => {});
  }
}

export function registerPluginActions(): void {
  const id = {id: '插件 id'};
  registerAction({name: 'plugins.list', description: '已安装的插件', effect: 'read', params: {}}, () =>
    Object.values(plugins.get()).map(({manifest: {main: _main, ...manifest}, enabled, running, error, previous}) => ({
      manifest, enabled, running, error, previous: previous.map(item => item.version),
    })),
  );
  registerAction({name: 'plugins.source', description: '导出插件，返回完整的插件文件内容', effect: 'read', params: id}, args => {
    const plugin = plugins.get()[args.id];
    if (!plugin) throw new Error('没有安装这个插件');
    return JSON.stringify(plugin.manifest, null, 2);
  });
  registerAction(
    {name: 'plugins.inspect', description: '检查插件文件并试启动，不安装', effect: 'read', params: {text: '插件文件内容'}},
    async ({text}) => {
      const manifest = parseManifest(text);
      const {main: _main, ...summary} = manifest;
      return {manifest: summary, trial: await tryPlugin(manifest)};
    },
  );
  registerAction({name: 'plugins.install', description: '安装或更新插件', effect: 'sensitive', params: {text: '插件文件内容'}}, ({text}) =>
    installPlugin(parseManifest(text)),
  );
  registerAction({name: 'plugins.enable', description: '启用或停用插件', effect: 'sensitive', params: {...id, enabled: 'true 或 false'}}, args =>
    setPluginEnabled(args.id, args.enabled),
  );
  registerAction({name: 'plugins.rollback', description: '退回插件的上一个版本', effect: 'sensitive', params: id}, args => rollbackPlugin(args.id));
  registerAction({name: 'plugins.remove', description: '卸载插件并删除它的数据', effect: 'sensitive', params: id}, args => removePlugin(args.id));
  plugins.subscribe(() => emit('plugins.changed'));
}
