import {act, create} from 'react-test-renderer';
import {agent, applyDrafts, dismissDrafts, loadAgent, previewDrafts, send, undoChanges} from '../core/agent';
import {createAura} from '../core/aura';
import {activate, connectSdk, describeModule, loadModules, resolve} from '../core/modules';
import {slotComponent} from '../core/Slot';
import {loadTheme, themeSettings} from '../core/theme';
import {TrialStage} from '../core/trial';
import {createSdk} from '../sdk/create';
import {native} from './helpers';

const CARD = 'component/comic-card';
const tool = (name: string, args: object) => ({role: 'assistant', content: null, tool_calls: [{id: name, type: 'function', function: {name, arguments: JSON.stringify(args)}}]});
const say = (content: string) => ({role: 'assistant', content});

/** Replays a scripted model and keeps what it was sent. */
function model(...replies: object[]) {
  const requests: any[] = [];
  native.answers['ai.complete'] = args => {
    requests.push(JSON.parse(JSON.stringify(args)));
    return replies.shift() ?? say('完');
  };
  return requests;
}
const ask = (text: string) => act(async () => send(text));
const last = () => agent.get().messages.at(-1)!;

beforeAll(async () => {
  native.reset();
  connectSdk(owner => createSdk(createAura({owner})), slotComponent);
  await loadTheme();
  await act(async () => void create(<TrialStage />));
});
beforeEach(async () => {
  native.reset();
  jest.spyOn(console, 'error').mockImplementation(() => {});
  await loadModules();
  await loadAgent();
});

test('it repairs a failing edit and hands over only the version that works', async () => {
  const requests = model(
    tool('edit_module', {id: CARD, note: '加标记', source: `export default () => { throw new Error('写错了'); }`}),
    tool('edit_module', {id: CARD, note: '加标记', source: `import {Text} from '@aura/sdk'; export default () => <Text>新卡片</Text>;`}),
    say('卡片改好了，可以先预览。'),
  );
  await ask('改一下卡片');
  expect(requests[1].messages.at(-1).content).toContain('写错了');
  expect(requests[2].messages.at(-1).content).toContain('新卡片');
  expect(last()).toMatchObject({text: '卡片改好了，可以先预览。', draftState: 'pending', drafts: [{id: CARD}]});
  expect(resolve(CARD)?.origin).toBe('factory');

  previewDrafts(last());
  expect(resolve(CARD)?.origin).toBe('preview');
  dismissDrafts(last());
  expect(resolve(CARD)?.origin).toBe('factory');

  await applyDrafts(last());
  expect(resolve(CARD)?.origin).toBe('version');
  expect(describeModule(CARD).versions[0]).toMatchObject({author: 'ai', note: '加标记'});
  await activate(CARD, null);
});

test('an edit that never works is not offered', async () => {
  model(tool('edit_module', {id: CARD, note: '', source: 'export default 1('}), say('没修好，卡在语法上。'));
  await ask('改一下');
  expect(last().drafts).toBeUndefined();
});

test('theme changes apply at once and can be undone', async () => {
  const before = themeSettings.get();
  model(tool('call_action', {name: 'theme.set', args: {seed: '#112233'}}), say('换好了。'));
  await ask('换成深蓝');
  expect(themeSettings.get().seed).toBe('#112233');
  await undoChanges(last());
  expect(themeSettings.get()).toEqual(before);
});

test('it cannot run sensitive actions', async () => {
  const requests = model(tool('call_action', {name: 'comments.post', args: {}}), say('这个要你自己来。'));
  await ask('帮我发条评论');
  expect(requests[1].messages.at(-1).content).toContain('用户自己操作');
  expect(native.calls.some(item => item.name === 'comments.post')).toBe(false);
});

test('service errors are shown and left out of later requests', async () => {
  native.answers['ai.complete'] = () => {
    throw new Error('AI 服务返回 HTTP 500');
  };
  await ask('在吗');
  expect(last()).toMatchObject({failed: true, text: 'AI 服务返回 HTTP 500'});
  const requests = model(say('在'));
  await ask('现在呢');
  expect(JSON.stringify(requests[0].messages)).not.toContain('HTTP 500');
});
