import {Component, type ComponentType, type ReactNode} from 'react';
import {Pressable, Text, View} from 'react-native';
import {moduleRevision, reportFailure, resolve} from './modules';
import {useStore} from './store';
import {useTheme} from './theme';

interface BoundaryProps {
  onError: (error: unknown) => void;
  fallback: (retry: () => void) => ReactNode;
  children: ReactNode;
}

export class Boundary extends Component<BoundaryProps, {failed: boolean}> {
  state = {failed: false};

  static getDerivedStateFromError() {
    return {failed: true};
  }

  componentDidCatch(error: unknown) {
    this.props.onError(error);
  }

  render() {
    return this.state.failed ? this.props.fallback(() => this.setState({failed: false})) : this.props.children;
  }
}

/** The latest props each module was shown with, so a trial can use realistic ones. */
export const lastProps = new Map<string, Record<string, unknown>>();

function Broken({retry}: {retry: () => void}) {
  const {colors, radius} = useTheme();
  return (
    <View style={{margin: 16, padding: 16, borderRadius: radius.medium, backgroundColor: colors.surfaceContainer}}>
      <Text style={{color: colors.onSurface}}>这一块没能显示出来。</Text>
      <Pressable onPress={retry} hitSlop={12} style={{marginTop: 8}}>
        <Text style={{color: colors.primary, fontWeight: '600'}}>重试</Text>
      </Pressable>
    </View>
  );
}

/** Shows whichever implementation of a module is in effect and falls back when it crashes. */
export function Slot({id, ...props}: {id: string} & Record<string, any>) {
  useStore(moduleRevision);
  const current = resolve(id);
  if (!current) return null;
  lastProps.set(id, props);
  const Implementation = current.component;
  return (
    <Boundary
      key={current.key}
      onError={error => reportFailure(id, current.key, error)}
      fallback={retry => (current.origin === 'factory' ? <Broken retry={retry} /> : null)}>
      <Implementation {...props} />
    </Boundary>
  );
}

const slots = new Map<string, ComponentType<any>>();

export function slotComponent(id: string): ComponentType<any> {
  let component = slots.get(id);
  if (!component) {
    component = props => <Slot {...props} id={id} />;
    slots.set(id, component);
  }
  return component;
}
