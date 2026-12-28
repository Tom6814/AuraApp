import {act, create, type ReactTestRenderer} from 'react-test-renderer';
import {createAura} from '../core/aura';
import {activate, build, commit, connectSdk, describeModule, loadModules, resolve, setPreview, sourceOf} from '../core/modules';
import {Slot, slotComponent} from '../core/Slot';
import {factoryModules} from '../generated/modules';
import {createSdk} from '../sdk/create';
import {native} from './helpers';

const CARD = 'component/comic-card';
const good = (text: string) => `import {Text} from '@aura/sdk';\nexport default function Card() { return <Text>${text}</Text>; }`;
const crashing = `export default function Card() { throw new Error('坏了'); }`;
const comic = {id: '1', source: 'jm', title: '原版标题', coverUrl: null, author: null, tags: []};

let view: ReactTestRenderer;
const shown = () => JSON.stringify(view.toJSON());
const render = async () => {
  await act(async () => {
    view = create(<Slot id={CARD} comic={comic} />);
  });
};

beforeAll(() => connectSdk(owner => createSdk(createAura({owner, data: 'app'})), slotComponent));
beforeEach(async () => {
  native.reset();
  setPreview(CARD, null);
  await loadModules();
  jest.spyOn(console, 'error').mockImplementation(() => {});
});
afterEach(async () => {
  await act(async () => view?.unmount());
  jest.restoreAllMocks();
});

test('every built-in module also runs from its own source', () => {
  for (const [id, {source}] of Object.entries(factoryModules)) {
    expect(typeof build(id, source)).toBe('function');
  }
});

test('a saved version replaces the original while running, and can be undone', async () => {
  await render();
  expect(shown()).toContain('原版标题');
  await act(async () => void (await commit(CARD, good('新版'), '改文字', 'ai')));
  expect(shown()).toContain('新版');
  await act(async () => activate(CARD, null));
  expect(shown()).toContain('原版标题');
  await act(async () => activate(CARD, 1));
  expect(shown()).toContain('新版');
});

test('a crashing version is replaced by the original and stays off after a restart', async () => {
  await commit(CARD, crashing, '有问题', 'ai');
  await render();
  expect(shown()).toContain('原版标题');
  expect(describeModule(CARD)).toMatchObject({active: null, broken: '坏了', origin: 'factory'});
  await loadModules();
  expect(resolve(CARD)?.origin).toBe('factory');
});

test('a version that cannot be compiled is never saved', async () => {
  await expect(commit(CARD, 'export default function (', '', 'ai')).rejects.toThrow();
  await expect(commit(CARD, `import fs from 'fs'; export default () => null`, '', 'ai')).rejects.toThrow('不能导入 fs');
  expect(describeModule(CARD).versions).toHaveLength(0);
});

test('safe mode shows the originals without losing saved versions', async () => {
  await commit(CARD, good('新版'), '', 'ai');
  await loadModules(true);
  expect(resolve(CARD)?.origin).toBe('factory');
  expect(describeModule(CARD).active).toBe(1);
  expect(sourceOf(CARD)).toContain('新版');
});
