import {sdkGuide} from '../generated/modules';
import {call, describeActions, emit, findAction, registerAction} from './actions';
import {journal, messageOf, record} from './journal';
import {build, checkModuleId, commit, listModules, setPreview, sourceOf, titleOf} from './modules';
import {nav} from './nav';
import {installPlugin, parseManifest, type PluginManifest, plugins, tryPlugin} from './plugins';
import {readJson, writeJson} from './storage';
import {createStore} from './store';
import {tryModule} from './trial';

export interface ModuleDraft {
  kind: 'module';
  id: string;
  title: string;
  source: string;
  note: string;
}
export interface PluginDraft {
  kind: 'plugin';
  id: string;
  title: string;
  manifest: PluginManifest;
  note: string;
}
export type Draft = ModuleDraft | PluginDraft;

export interface ChatMessage {
  id: number;
  role: 'user' | 'assistant';
  text: string;
  at: number;
  /** Tested changes waiting for the user. */
  drafts?: Draft[];
  draftState?: 'pending' | 'preview' | 'applied' | 'dismissed';
  /** Calls that put back what AI changed directly, such as the theme. */
  undo?: {label: string; name: string; args: Record<string, unknown>}[];
  failed?: boolean;
}

export interface AgentState {
  messages: ChatMessage[];
  /** What it is doing right now, or null when idle. */
  activity: string | null;
}

interface ApiMessage {
  role: string;
  content: string | null;
  tool_calls?: {id: string; type: 'function'; function: {name: string; arguments: string}}[];
  tool_call_id?: string;
}

const MAX_STEPS = 24;
const RECENT_MESSAGES = 24;
const KEPT_MESSAGES = 400;

export const agent = createStore<AgentState>({messages: [], activity: null});
let run = 0;

/** Each reversible action and the call that reverses it, given the result of the first. */
const reversible: Record<string, string> = {'theme.set': '主题', 'dock.set': '底栏'};

const instructions = `你是 Aura 里的助手。Aura 是漫画和小说阅读客户端，用户在聊天里找内容、聊作品，也会让你改界面、写插件。

说话：用中文，自然、简短，像熟人。不用 emoji，不写客套话。每次都要有一句真正的回复，说明做了什么或回答什么。聊剧情不要剧透用户没读到的部分。

改界面：
1. 界面由模块组成。先用 list_modules 找到目标，再用 read_module 读现在的源码，第一次写代码前读 read_guide。
2. 用 edit_module 提交修改。它会在后台真实渲染并返回报错、显示出的文字和按钮。小改动用 edits，整体重写才用 source。
3. 新增或改动的按钮要放进 press，确认按下后调用了正确的动作。
4. 有报错就继续修。不能把没通过试运行的修改说成做好了；修不好就直说卡在哪里。
5. 通过的修改会自动附在你的回复下面，由用户预览和应用。你不能替用户应用，也不要说已经生效。
6. 只做用户要的改动，保留原有功能。颜色用主题色，不写死。

换颜色、深浅色、圆角或底栏顺序不用改代码，用 call_action 调 theme.set 或 dock.set，会立即生效并且可以撤销。
需要新数据源、监听事件或同时改多处时写插件，用 edit_plugin。
用户问阅读进度、历史、收藏、搜索时，用 call_action 查真实数据，不要猜。`;

const parameters = (properties: Record<string, unknown>, required: string[] = []) => ({type: 'object', properties, required});
const text = (description: string) => ({type: 'string', description});

const toolSpecs = [
  {name: 'list_modules', description: '列出全部界面模块：id、名称、当前来源', parameters: parameters({})},
  {name: 'read_module', description: '读取一个模块现在生效的源码', parameters: parameters({id: text('模块 id')}, ['id'])},
  {name: 'read_guide', description: '读取编写模块和插件的说明：组件、动作、事件、可用区域和例子', parameters: parameters({})},
  {
    name: 'edit_module',
    description: '修改或新建模块并试运行。通过后成为待用户确认的草稿；再次修改同一模块时在草稿上继续',
    parameters: parameters(
      {
        id: text('模块 id；新页面用 page/<名字>'),
        note: text('一句话说明改了什么，给用户看'),
        edits: {
          type: 'array',
          description: '逐处替换，find 必须与源码完全一致且只出现一次',
          items: parameters({find: text('原文'), replace: text('新内容')}, ['find', 'replace']),
        },
        source: text('完整的 TSX 源码，与 edits 二选一'),
        press: {type: 'array', items: {type: 'string'}, description: '试运行时依次按下的按钮文字'},
        props: {type: 'object', description: '试运行用的属性；省略则用这个模块最近一次显示时的属性'},
      },
      ['id', 'note'],
    ),
  },
  {
    name: 'edit_plugin',
    description: '新建或更新插件并试启动。通过后成为待用户确认的草稿',
    parameters: parameters(
      {
        note: text('一句话说明，给用户看'),
        id: text('插件 id'), name: text('名称'), version: text('版本号'), description: text('插件说明'),
        permissions: {type: 'array', items: {type: 'string'}, description: '用到的敏感动作的前缀'},
        main: text('TSX 源码，导出 activate(aura)'),
      },
      ['note', 'id', 'name', 'main'],
    ),
  },
  {name: 'read_plugin', description: '读取已安装插件的源码；不给 id 则列出插件', parameters: parameters({id: text('插件 id')})},
  {name: 'list_actions', description: '列出可用动作和参数', parameters: parameters({prefix: text('只看某一类，如 catalog')})},
  {
    name: 'call_action',
    description: '执行一个动作，返回结果。敏感动作（登录、发评论、删除等）不能由你执行',
    parameters: parameters({name: text('动作名'), args: {type: 'object', description: '参数'}}, ['name']),
  },
  {name: 'recent_errors', description: '最近的界面和插件报错', parameters: parameters({})},
];

const tools = toolSpecs.map(spec => ({type: 'function', function: spec}));

const labels: Record<string, string> = {
  list_modules: '正在看界面结构', read_module: '正在读源码', read_guide: '正在查说明', edit_module: '正在修改并试运行',
  edit_plugin: '正在写插件并试运行', read_plugin: '正在读插件', list_actions: '正在查可用功能', call_action: '正在查询', recent_errors: '正在看报错',
};

export function applyEdits(source: string, edits: {find: string; replace: string}[]): string {
  return edits.reduce((current, {find, replace}, index) => {
    const parts = current.split(find);
    if (!find || parts.length === 1) throw new Error(`第 ${index + 1} 处替换没有找到原文`);
    if (parts.length > 2) throw new Error(`第 ${index + 1} 处替换的原文出现了 ${parts.length - 1} 次，请多带一些上下文`);
    return parts.join(replace);
  }, source);
}

interface Work {
  drafts: Map<string, Draft>;
  undo: NonNullable<ChatMessage['undo']>;
}

async function useTool(name: string, args: any, work: Work): Promise<unknown> {
  switch (name) {
    case 'list_modules':
      return listModules().map(({id, title, origin, broken}) => ({id, title, origin, broken}));
    case 'read_module':
      return sourceOf(args.id) ?? '这个模块没有可读的源码，可能来自插件；请用 read_plugin。';
    case 'read_guide':
      return sdkGuide;
    case 'edit_module': {
      checkModuleId(args.id);
      const key = `module:${args.id}`;
      const draft = work.drafts.get(key) as ModuleDraft | undefined;
      const base = draft?.source ?? sourceOf(args.id);
      if (!args.source && !args.edits?.length) throw new Error('需要提供 edits 或 source');
      if (!args.source && base == null) throw new Error('新模块要提供完整的 source');
      const source: string = args.source ?? applyEdits(base!, args.edits);
      const result = await tryModule(args.id, source, {props: args.props, press: args.press});
      if (result.ok) work.drafts.set(key, {kind: 'module', id: args.id, title: titleOf(args.id), source, note: args.note});
      return result.ok ? result : {...result, hint: '这次修改没有保存，下次 edits 仍以上一次通过的源码为准。'};
    }
    case 'edit_plugin': {
      const {note, ...fields} = args;
      const manifest = parseManifest({...fields, format: 'aura.plugin/v2'});
      const result = await tryPlugin(manifest);
      if (result.ok) work.drafts.set(`plugin:${manifest.id}`, {kind: 'plugin', id: manifest.id, title: manifest.name, manifest, note});
      return result;
    }
    case 'read_plugin':
      if (args.id) return plugins.get()[args.id]?.manifest ?? '没有安装这个插件';
      return Object.values(plugins.get()).map(({manifest, enabled, error}) => ({id: manifest.id, name: manifest.name, enabled, error}));
    case 'list_actions':
      return describeActions().filter(spec => spec.name.startsWith(args.prefix ?? ''));
    case 'call_action': {
      const spec = findAction(args.name);
      if (!spec) throw new Error(`没有名为 ${args.name} 的动作`);
      if (spec.effect === 'sensitive') throw new Error('这个动作需要用户自己操作');
      const result = await call(args.name, args.args ?? {});
      if (reversible[args.name]) {
        work.undo.push({label: `撤销${reversible[args.name]}修改`, name: args.name, args: result as Record<string, unknown>});
      }
      return result ?? '完成';
    }
    case 'recent_errors':
      return journal.get().slice(0, 20);
    default:
      throw new Error(`没有名为 ${name} 的工具`);
  }
}

function clip(value: unknown): string {
  const result = typeof value === 'string' ? value : JSON.stringify(value);
  return result.length > 24_000 ? `${result.slice(0, 24_000)}\n…（内容过长，已截断）` : result;
}

/** What the model sees of earlier turns: words, plus what became of proposed changes. */
function recall(message: ChatMessage): ApiMessage {
  const states = {pending: '等待确认', preview: '预览中', applied: '用户已应用', dismissed: '用户放弃了'};
  const drafts = message.drafts?.map(draft => `［修改 ${draft.id}：${draft.note}，${states[message.draftState ?? 'pending']}］`).join('') ?? '';
  return {role: message.role, content: message.text + drafts};
}

function save(): void {
  writeJson('chat', agent.get().messages.slice(-KEPT_MESSAGES)).catch(error => record('chat', error));
}

function append(message: Omit<ChatMessage, 'id' | 'at'>): void {
  agent.set(state => ({
    ...state,
    messages: [...state.messages, {...message, id: (state.messages.at(-1)?.id ?? 0) + 1, at: Date.now()}],
  }));
  save();
}

function patch(id: number, change: Partial<ChatMessage>): void {
  agent.set(state => ({...state, messages: state.messages.map(message => (message.id === id ? {...message, ...change} : message))}));
  save();
}

/** Answers one message. It keeps going when the chat page is closed. */
export async function send(input: string): Promise<void> {
  const content = input.trim();
  if (!content || agent.get().activity) return;
  const id = ++run;
  const active = () => run === id;
  append({role: 'user', text: content});
  agent.set(state => ({...state, activity: '正在想'}));

  const work: Work = {drafts: new Map(), undo: []};
  const {tab, stack} = nav.get();
  const messages: ApiMessage[] = [
    {role: 'system', content: `${instructions}\n\n用户打开聊天前后的页面：${stack.at(-1)?.page ?? tab}。`},
    ...agent.get().messages.slice(-RECENT_MESSAGES).filter(message => !message.failed).map(recall),
  ];
  const finish = (reply: string, failed = false) =>
    append({
      role: 'assistant', text: reply, failed,
      ...(work.drafts.size ? {drafts: [...work.drafts.values()], draftState: 'pending' as const} : {}),
      ...(work.undo.length ? {undo: work.undo.reverse()} : {}),
    });

  try {
    for (let step = 0; active(); step++) {
      const last = step === MAX_STEPS;
      if (last) messages.push({role: 'system', content: '步骤已用完。不要再调用工具，如实说明做到了哪里、还差什么。'});
      const reply = await call<ApiMessage>('ai.complete', {messages, ...(last ? {} : {tools})});
      if (!active()) return;
      if (!reply.tool_calls?.length || last) {
        finish(reply.content?.trim() || '这次没有得到有效的回复，可以再说一次吗？', !reply.content?.trim());
        return;
      }
      messages.push({role: 'assistant', content: reply.content ?? null, tool_calls: reply.tool_calls});
      for (const {id: callId, function: request} of reply.tool_calls) {
        if (!active()) return;
        agent.set(state => ({...state, activity: labels[request.name] ?? '正在处理'}));
        let result: unknown;
        try {
          result = await useTool(request.name, request.arguments ? JSON.parse(request.arguments) : {}, work);
        } catch (error) {
          result = {error: messageOf(error)};
        }
        messages.push({role: 'tool', tool_call_id: callId, content: clip(result ?? null)});
      }
      agent.set(state => ({...state, activity: '正在想'}));
    }
  } catch (error) {
    if (active()) finish(messageOf(error), true);
  } finally {
    if (active()) agent.set(state => ({...state, activity: null}));
  }
}

export function stopAgent(): void {
  if (!agent.get().activity) return;
  run++;
  agent.set(state => ({...state, activity: null}));
  append({role: 'assistant', text: '已停下。', failed: true});
}

export function previewDrafts(message: ChatMessage): void {
  message.drafts?.forEach(draft => draft.kind === 'module' && setPreview(draft.id, build(draft.id, draft.source)));
  patch(message.id, {draftState: 'preview'});
}

function clearPreview(message: ChatMessage): void {
  message.drafts?.forEach(draft => draft.kind === 'module' && setPreview(draft.id, null));
}

export async function applyDrafts(message: ChatMessage): Promise<void> {
  clearPreview(message);
  for (const draft of message.drafts ?? []) {
    if (draft.kind === 'module') await commit(draft.id, draft.source, draft.note, 'ai');
    else await installPlugin(draft.manifest);
  }
  patch(message.id, {draftState: 'applied'});
}

export function dismissDrafts(message: ChatMessage): void {
  clearPreview(message);
  patch(message.id, {draftState: 'dismissed'});
}

export async function undoChanges(message: ChatMessage): Promise<void> {
  for (const step of message.undo ?? []) await call(step.name, step.args);
  patch(message.id, {undo: undefined});
}

export async function clearChat(): Promise<void> {
  stopAgent();
  agent.set({messages: [], activity: null});
  await writeJson('chat', undefined);
}

export async function loadAgent(): Promise<void> {
  const messages = await readJson<ChatMessage[]>('chat', []);
  // Previews do not survive a restart.
  agent.set({
    activity: null,
    messages: messages.map(message => (message.draftState === 'preview' ? {...message, draftState: 'pending'} : message)),
  });
}

export function registerChatActions(): void {
  const params = {id: '消息 id'};
  const withMessage = (handler: (message: ChatMessage) => unknown) => ({id}: {id: number}) => {
    const message = agent.get().messages.find(item => item.id === id);
    if (!message) throw new Error('没有这条消息');
    return handler(message);
  };
  const add = (name: string, description: string, handler: (message: ChatMessage) => unknown) =>
    registerAction({name, description, effect: 'sensitive', params}, withMessage(handler));
  registerAction({name: 'chat.state', description: '主对话的消息和助手正在做的事', effect: 'read', params: {}}, () => agent.get());
  registerAction({name: 'chat.send', description: '给助手发一条消息', effect: 'sensitive', params: {text: '内容'}}, ({text: content}) => {
    // Not awaited: the answer can take minutes and arrives through chat.changed.
    void send(content);
  });
  registerAction({name: 'chat.stop', description: '让助手停下', effect: 'sensitive', params: {}}, stopAgent);
  registerAction({name: 'chat.clear', description: '清空主对话', effect: 'sensitive', params: {}}, clearChat);
  add('chat.preview', '预览助手提出的修改', previewDrafts);
  add('chat.apply', '应用助手提出的修改', applyDrafts);
  add('chat.dismiss', '放弃助手提出的修改', dismissDrafts);
  add('chat.undo', '撤销助手直接做的设置修改', undoChanges);
  agent.subscribe(() => emit('chat.changed'));
}
