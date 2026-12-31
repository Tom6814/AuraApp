import {AppState} from 'react-native';
import {createSdk} from '../sdk/create';
import {call, connectNativeEvents, describeActions, on, registerAction} from './actions';
import {loadAgent, registerChatActions} from './agent';
import {createAura} from './aura';
import {clearQueries} from './hooks';
import {messageOf, record} from './journal';
import {activate, connectSdk, listModules, loadModules, resolve, restoreAll} from './modules';
import {loadNavigation} from './nav';
import {loadPlugins, registerPluginActions} from './plugins';
import {slotComponent} from './Slot';
import {readJson, writeJson} from './storage';
import {createStore} from './store';
import {loadTheme} from './theme';
import {registerToast, showToast} from './toast';
import type {AppState as LaunchState} from './types';

/** Built into the shell, so no change can take it away. */
export const VERSIONS_PAGE = 'versions';

export const pageExists = (page: string) => page === VERSIONS_PAGE || resolve(`page/${page}`) !== null;

export interface Session extends LaunchState {
  /** Aura user, or null when signed out or in local mode. */
  user: string | null;
}

export const session = createStore<Session | null>(null);
/** True when changes and plugins are off because the app failed to start with them. */
export const safeMode = createStore(false);

const FAILED_STARTS = 2;
const HEALTHY_AFTER = 5000;

/** Errors in handlers would otherwise close the app, so one bad button could take reading down with it. */
function surviveErrors(): void {
  const {ErrorUtils} = globalThis as unknown as {
    ErrorUtils: {setGlobalHandler(handler: (error: unknown, fatal?: boolean) => void): void; getGlobalHandler(): (error: unknown, fatal?: boolean) => void};
  };
  const original = ErrorUtils.getGlobalHandler();
  ErrorUtils.setGlobalHandler((error, fatal) => {
    record('app', error);
    if (__DEV__) original(error, fatal);
    else if (fatal) showToast(`出了点问题：${messageOf(error)}`);
  });
}

async function countStart(): Promise<boolean> {
  const failures = await readJson('boot', 0);
  await writeJson('boot', failures + 1);
  const healthy = () => {
    subscription.remove();
    clearTimeout(timer);
    writeJson('boot', 0).catch(error => record('boot', error));
  };
  const timer = setTimeout(healthy, HEALTHY_AFTER);
  // Leaving quickly is not a crash: a frozen app would not hear this.
  const subscription = AppState.addEventListener('change', state => {
    if (state === 'background') healthy();
  });
  return failures >= FAILED_STARTS;
}

function registerUiActions(): void {
  registerAction({name: 'app.session', description: '当前模式、版本和登录的 Aura 用户', effect: 'read', params: {}}, () => session.get());
  registerAction({name: 'actions.list', description: '列出全部动作', effect: 'read', params: {}}, describeActions);
  registerAction({name: 'modules.list', description: '列出全部界面模块', effect: 'read', params: {}}, () =>
    listModules().map(({id, title, origin}) => ({id, title, origin})),
  );
  registerAction(
    {name: 'modules.activate', description: '切换模块的版本；version 省略则恢复原版', effect: 'sensitive', params: {id: '模块 id', 'version?': '版本号'}},
    ({id, version}) => activate(id, version ?? null),
  );
  registerAction({name: 'modules.restoreAll', description: '全部恢复原版，历史版本仍保留', effect: 'sensitive', params: {}}, restoreAll);
}

export async function boot(): Promise<void> {
  surviveErrors();
  connectNativeEvents();
  connectSdk(owner => createSdk(createAura({owner, data: 'app'})), slotComponent);
  registerToast();
  registerUiActions();
  registerPluginActions();
  registerChatActions();
  const [unsafe, state] = await Promise.all([countStart(), call<LaunchState>('app.state'), loadTheme()]);
  safeMode.set(unsafe);
  await loadModules(unsafe);
  await loadNavigation(pageExists);
  await Promise.all([loadPlugins(unsafe), loadAgent()]);

  on('module.failed', ({title}) => showToast(`“${title}”的修改出错，已恢复到能用的版本`));
  on('session.changed', ({user}) => {
    clearQueries();
    session.set(current => current && {...current, user});
  });
  on('mode.changed', () => void refreshSession());
  on('accounts.changed', () => clearQueries());
  session.set({...state, user: null});
  if (state.mode === 'aura') await refreshSession();
}

export async function refreshSession(): Promise<void> {
  clearQueries();
  const state = await call<LaunchState>('app.state');
  const user = state.mode === 'aura' ? await call<string | null>('session.user') : null;
  session.set({...state, user});
}
