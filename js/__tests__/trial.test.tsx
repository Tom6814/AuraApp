import {act, create, type ReactTestRenderer} from 'react-test-renderer';
import {createAura} from '../core/aura';
import {connectSdk} from '../core/modules';
import {registerAction} from '../core/actions';
import {slotComponent} from '../core/Slot';
import {factoryModules} from '../generated/modules';
import {tryModule, TrialStage, type TrialResult} from '../core/trial';
import {applyEdits} from '../core/agent';
import {createSdk} from '../sdk/create';
import {native} from './helpers';

const comic = {id: '1', source: 'jm', title: '某漫画', coverUrl: null, author: null, tags: []};
const chapters = [1, 2, 3].map(index => ({id: `c${index}`, title: `第 ${index} 话`, index}));

let stage: ReactTestRenderer;
beforeAll(async () => {
  native.reset();
  connectSdk(owner => createSdk(createAura({owner})), slotComponent);
  registerAction({name: 'nav.open', description: '', effect: 'write', params: {}}, () => {});
  registerAction({name: 'ui.toast', description: '', effect: 'write', params: {}}, () => {});
  await act(async () => {
    stage = create(<TrialStage />);
  });
});
afterAll(() => act(() => stage.unmount()));

async function trial(...args: Parameters<typeof tryModule>): Promise<TrialResult> {
  let result!: TrialResult;
  await act(async () => {
    result = await tryModule(...args);
  });
  return result;
}

test('the three-column edit works and its buttons still open the reader', async () => {
  const source = applyEdits(factoryModules['detail/chapters'].source, [{find: 'const COLUMNS = 2', replace: 'const COLUMNS = 3'}]);
  const result = await trial('detail/chapters', source, {props: {comic, chapters}, press: ['第 2 话']});
  expect(result.errors).toEqual([]);
  expect(result.outline).toContain('[按钮] 第 2 话');
  expect(result.intercepted).toEqual([{name: 'nav.open', args: {page: 'reader', params: expect.objectContaining({chapterId: 'c2'})}}]);
});

test('reports crashes and missing buttons', async () => {
  jest.spyOn(console, 'error').mockImplementation(() => {});
  const crash = await trial('detail/chapters', `export default () => { throw new Error('没有这个变量'); }`);
  expect(crash).toMatchObject({ok: false, errors: ['没有这个变量']});
  const missing = await trial('detail/chapters', factoryModules['detail/chapters'].source, {props: {comic, chapters}, press: ['不存在']});
  expect(missing.ok).toBe(false);
});

test('edits must match exactly one place', () => {
  expect(applyEdits('a b a', [{find: 'b', replace: '$&c'}])).toBe('a $&c a');
  expect(() => applyEdits('a b a', [{find: 'a', replace: 'x'}])).toThrow('2 次');
  expect(() => applyEdits('a', [{find: 'z', replace: 'x'}])).toThrow('没有找到');
});
