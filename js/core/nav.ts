import {emit, registerAction} from './actions';
import {readJson, writeJson} from './storage';
import {createStore} from './store';

export interface Route {
  key: number;
  page: string;
  params: Record<string, unknown>;
}

export interface NavState {
  tab: string;
  visited: string[];
  stack: Route[];
}

export const factoryDock = ['home', 'library', 'downloads', 'chat', 'more'];
/** Always present, so settings and undo stay reachable whatever the dock looks like. */
export const FIXED_TAB = 'more';

export const dock = createStore<string[]>(factoryDock);
export const nav = createStore<NavState>({tab: 'home', visited: ['home'], stack: []});

let nextKey = 1;

export function openPage(page: string, params: Record<string, unknown> = {}, replace = false): void {
  nav.set(state => {
    const stack = replace ? state.stack.slice(0, -1) : state.stack;
    return {...state, stack: [...stack, {key: nextKey++, page, params}]};
  });
  emit('nav.changed', {page, params});
}

export function goBack(): boolean {
  const {stack} = nav.get();
  if (stack.length === 0) return false;
  nav.set(state => ({...state, stack: state.stack.slice(0, -1)}));
  const top = nav.get().stack.at(-1);
  emit('nav.changed', {page: top?.page ?? nav.get().tab, params: top?.params ?? {}});
  return true;
}

export function selectTab(tab: string): void {
  nav.set(state => ({
    tab,
    visited: state.visited.includes(tab) ? state.visited : [...state.visited, tab],
    stack: [],
  }));
  emit('nav.changed', {page: tab, params: {}});
}

export function normalizeDock(items: unknown): string[] {
  const list = Array.isArray(items) ? items.filter((item): item is string => typeof item === 'string') : factoryDock;
  const unique = [...new Set(list)].filter(item => item !== FIXED_TAB).slice(0, 4);
  return [...unique, FIXED_TAB];
}

export async function loadNavigation(pageExists: (page: string) => boolean): Promise<void> {
  const requirePage = (page: string) => {
    if (!pageExists(page)) throw new Error(`没有名为 ${page} 的页面`);
  };
  registerAction(
    {
      name: 'nav.open', description: '打开一个页面', effect: 'write',
      params: {page: '页面名，即模块 page/<名字> 的名字', 'params?': '传给页面的属性', 'replace?': '替换当前页面'},
    },
    ({page, params, replace}) => {
      requirePage(page);
      openPage(page, params, replace);
    },
  );
  registerAction({name: 'nav.back', description: '返回上一页', effect: 'write', params: {}}, () => goBack());
  registerAction({name: 'nav.tab', description: '切换底栏页面', effect: 'write', params: {page: '页面名'}}, ({page}) => {
    requirePage(page);
    selectTab(page);
  });
  registerAction({name: 'nav.current', description: '用户现在看到的页面', effect: 'read', params: {}}, () => {
    const {tab, stack} = nav.get();
    return stack.at(-1) ?? {page: tab, params: {}};
  });
  registerAction({name: 'dock.get', description: '底栏页面顺序', effect: 'read', params: {}}, () => ({pages: dock.get()}));
  registerAction(
    {name: 'dock.set', description: '设置底栏页面，最多 5 个，more 固定在最后；返回修改前的设置', effect: 'write', params: {pages: '页面名数组'}},
    async ({pages}) => {
      const next = normalizeDock(pages);
      next.forEach(requirePage);
      const previous = {pages: dock.get()};
      dock.set(next);
      if (!next.includes(nav.get().tab)) selectTab(next[0]);
      await writeJson('dock', next);
      return previous;
    },
  );
  dock.set(normalizeDock(await readJson<unknown>('dock', factoryDock)));
}
