import {Component, type ComponentType, type ReactNode} from 'react';
import {View} from 'react-native';
import {createAura} from './aura';
import {messageOf} from './journal';
import {build} from './modules';
import {Boundary, lastProps} from './Slot';
import {createStore, useStore} from './store';

export interface TrialResult {
  ok: boolean;
  errors: string[];
  /** Visible text, with buttons marked. */
  outline: string[];
  /** What each requested press did. */
  presses: {label: string; result: string}[];
  /** Changes the module asked for. They were recorded, not carried out. */
  intercepted: {name: string; args: Record<string, unknown>}[];
  note?: string;
}

interface Stage {
  key: number;
  component: ComponentType<any>;
  props: Record<string, unknown>;
  onError: (error: unknown) => void;
}

const stage = createStore<Stage | null>(null);
let root: Component | null = null;
let nextKey = 1;
let queue: Promise<unknown> = Promise.resolve();

class Root extends Component<{children: ReactNode}> {
  componentDidMount() {
    root = this;
  }
  componentWillUnmount() {
    root = null;
  }
  render() {
    return this.props.children;
  }
}

/** Where trials are really rendered: full size, but invisible and untouchable. */
export function TrialStage() {
  const current = useStore(stage);
  if (!current) return null;
  const {component: Subject} = current;
  return (
    <View
      pointerEvents="none"
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={{position: 'absolute', top: 0, left: 0, right: 0, bottom: 0, opacity: 0}}>
      <Root key={current.key}>
        <Boundary onError={current.onError} fallback={() => null}>
          <Subject {...current.props} />
        </Boundary>
      </Root>
    </View>
  );
}

interface Fiber {
  child: Fiber | null;
  sibling: Fiber | null;
  memoizedProps: any;
  type: any;
}

interface Pressed {
  label: string;
  press: () => unknown;
}

/** Reads what a mounted tree shows from React's own tree, without needing a screenshot. */
function inspect(from: Component | null): {outline: string[]; buttons: Pressed[]} {
  const outline: string[] = [];
  const buttons: Pressed[] = [];
  const textOf = (fiber: Fiber | null): string => {
    if (!fiber) return '';
    const props = fiber.memoizedProps;
    const own = typeof props === 'string' ? props : typeof props?.children === 'string' && !fiber.child ? props.children : '';
    return own + textOf(fiber.child) + textOf(fiber.sibling);
  };
  const isText = (fiber: Fiber) => fiber.type === 'RCTText' || fiber.type === 'Text' || fiber.type?.displayName === 'Text' || fiber.type?.name === 'Text';
  const visit = (fiber: Fiber | null, insideButton: boolean) => {
    for (let node = fiber; node; node = node.sibling) {
      const press = node.memoizedProps?.onPress;
      let inside = insideButton;
      if (!insideButton && typeof press === 'function' && !node.memoizedProps.disabled) {
        const props = node.memoizedProps;
        const label = String(props.accessibilityLabel ?? props.label ?? (props.title || textOf(node.child))).replace(/[\uE000-\uF8FF]/g, '').trim();
        buttons.push({label, press});
        outline.push(`[按钮] ${label}`);
        inside = true;
      } else if (isText(node)) {
        const text = textOf(node.child).replace(/[\uE000-\uF8FF]/g, '').trim();
        if (text && !insideButton) outline.push(text.slice(0, 120));
        continue;
      }
      visit(node.child, inside);
    }
  };
  visit((from as unknown as {_reactInternals: Fiber} | null)?._reactInternals.child ?? null, false);
  return {outline, buttons};
}

const wait = (milliseconds: number) => new Promise<void>(resolve => setTimeout(resolve, milliseconds));

async function perform(id: string, source: string, props: Record<string, unknown> | undefined, press: string[]): Promise<TrialResult> {
  const result: TrialResult = {ok: false, errors: [], outline: [], presses: [], intercepted: []};
  const {createSdk} = require('../sdk/create') as typeof import('../sdk/create');
  const stops: (() => void)[] = [];
  const aura = createAura({
    owner: `trial:${id}`,
    data: 'app',
    intercept: (name, args) => result.intercepted.push({name, args}),
    track: stop => stops.push(stop),
  });
  const known = props ?? lastProps.get(id);
  if (!known) result.note = '这个模块还没有显示过，试运行时没有传属性。可以用 props 参数提供。';
  try {
    const component = build(id, source, createSdk(aura));
    stage.set({key: nextKey++, component, props: known ?? {}, onError: error => result.errors.push(messageOf(error))});
    // Long enough for effects and cached data; slow requests show as loading.
    await wait(900);
    for (const label of result.errors.length ? [] : press) {
      const button = inspect(root).buttons.find(item => item.label.includes(label));
      const before = result.intercepted.length;
      if (!button) {
        result.presses.push({label, result: '没有找到这个按钮'});
        result.errors.push(`没有找到按钮“${label}”`);
        continue;
      }
      try {
        await button.press();
        await wait(200);
        const calls = result.intercepted.slice(before).map(item => `${item.name} ${JSON.stringify(item.args).slice(0, 200)}`);
        result.presses.push({label, result: calls.length ? `调用了 ${calls.join('；')}` : '没有调用动作'});
      } catch (error) {
        result.presses.push({label, result: `出错：${messageOf(error)}`});
        result.errors.push(messageOf(error));
      }
    }
    result.outline = inspect(root).outline.slice(0, 80);
    if (!result.errors.length && !result.outline.length) result.note = '没有报错，但也没有显示任何文字或按钮。';
  } catch (error) {
    result.errors.push(messageOf(error));
  } finally {
    stage.set(null);
    stops.forEach(stop => stop());
  }
  result.ok = result.errors.length === 0;
  return result;
}

/** Renders a changed module for real, out of sight, and reports what happened. One at a time. */
export function tryModule(id: string, source: string, options: {props?: Record<string, unknown>; press?: string[]} = {}): Promise<TrialResult> {
  const run = queue.then(() => perform(id, source, options.props, options.press ?? []));
  queue = run.catch(() => {});
  return run;
}
