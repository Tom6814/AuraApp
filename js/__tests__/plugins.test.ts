import {readFileSync} from 'fs';
import {join} from 'path';
import {call, connectNativeEvents, emit, findAction} from '../core/actions';
import {createAura} from '../core/aura';
import {connectSdk, resolve} from '../core/modules';
import {installPlugin, loadPlugins, parseManifest, PLUGIN_FORMAT, plugins, removePlugin, setPluginEnabled, tryPlugin} from '../core/plugins';
import {slotComponent} from '../core/Slot';
import {createSdk} from '../sdk/create';
import {native} from './helpers';

const plugin = (main: string, extra = {}) => parseManifest({format: PLUGIN_FORMAT, id: 'demo', name: '示例', main, ...extra});
const example = (name: string) => parseManifest(readFileSync(join(__dirname, '../../examples', `${name}.aura.json`), 'utf8'));
const settle = () => new Promise(resolvePromise => setTimeout(resolvePromise, 0));

beforeAll(async () => {
  connectSdk(owner => createSdk(createAura({owner})), slotComponent);
  connectNativeEvents();
  await loadPlugins(false);
});
beforeEach(async () => {
  for (const id of Object.keys(plugins.get())) await removePlugin(id);
  native.reset();
});

test('everything a plugin adds disappears when it is switched off, and returns when switched on', async () => {
  await installPlugin(example('reading-stats'));
  expect(resolve('page/reading-stats')?.origin).toBe('plugin');
  emit('history.changed', {source: 'jm', chapterId: 'c1', progress: 1});
  await settle();
  await settle();
  expect(await call('reading-stats.count')).toEqual({total: 1, today: 1});

  await setPluginEnabled('reading-stats', false);
  expect(resolve('page/reading-stats')).toBeNull();
  expect(findAction('reading-stats.count')).toBeUndefined();

  await setPluginEnabled('reading-stats', true);
  expect(await call('reading-stats.count')).toEqual({total: 1, today: 1});
});

test('a plugin source answers native requests', async () => {
  await installPlugin(example('demo-source'));
  native.emit('source.request', {id: 'r1', source: 'demo-source.main', method: 'comic', args: {id: '1'}});
  native.emit('source.request', {id: 'r2', source: 'demo-source.main', method: 'novels', args: {}});
  await settle();
  const replies = native.calls.filter(item => item.name === 'sources.respond').map(item => item.args);
  expect(replies.find(item => item.id === 'r1').value.summary.title).toBe('示例漫画一');
  expect(replies.find(item => item.id === 'r2').error).toContain('不支持');
});

test('a failed update keeps the working version', async () => {
  await installPlugin(plugin(`export const activate = aura => aura.action({name: 'demo.version', description: '', effect: 'read', params: {}}, () => 1);`));
  await expect(installPlugin(plugin(`export const activate = () => { throw new Error('不行'); };`, {version: '2.0.0'}))).rejects.toThrow('不行');
  expect(await call('demo.version')).toBe(1);
  expect(plugins.get().demo.manifest.version).toBe('1.0.0');
});

test('sensitive actions need a declared permission', async () => {
  const main = `export const activate = aura => aura.action({name: 'demo.post', description: '', effect: 'read', params: {}}, () => aura.call('comments.post', {}));`;
  await installPlugin(plugin(main));
  await expect(call('demo.post')).rejects.toThrow('comments 权限');
  await installPlugin(plugin(main, {permissions: ['comments']}));
  await call('demo.post');
  expect(native.calls.some(item => item.name === 'comments.post')).toBe(true);
});

test('a trial registers and changes nothing', async () => {
  const result = await tryPlugin(example('demo-source'));
  expect(result).toMatchObject({ok: true, registered: [expect.stringContaining('demo-source.main')]});
  expect(plugins.get()).toEqual({});
  expect(native.calls.some(item => item.name === 'sources.register')).toBe(false);
});
