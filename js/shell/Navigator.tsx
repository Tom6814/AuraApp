import {useEffect, useRef} from 'react';
import {Animated, BackHandler, Keyboard, View} from 'react-native';
import {pageExists, VERSIONS_PAGE} from '../core/boot';
import {moduleRevision} from '../core/modules';
import {dock, goBack, nav, type Route, selectTab} from '../core/nav';
import {Slot} from '../core/Slot';
import {useStore} from '../core/store';
import {useTheme} from '../core/theme';
import {Versions} from './Versions';

function Page({page, params}: {page: string; params?: Record<string, unknown>}) {
  return page === VERSIONS_PAGE ? <Versions {...params} /> : <Slot id={`page/${page}`} {...params} />;
}

function StackScreen({route, covered}: {route: Route; covered: boolean}) {
  const {colors} = useTheme();
  const enter = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    Animated.timing(enter, {toValue: 1, duration: 200, useNativeDriver: true}).start();
  }, [enter]);
  return (
    <Animated.View
      style={{
        position: 'absolute', top: 0, left: 0, right: 0, bottom: 0, backgroundColor: colors.surface,
        display: covered ? 'none' : 'flex', opacity: enter,
        transform: [{translateY: enter.interpolate({inputRange: [0, 1], outputRange: [32, 0]})}],
      }}>
      <Page page={route.page} params={route.params} />
    </Animated.View>
  );
}

export function Navigator() {
  const {tab, visited, stack} = useStore(nav);
  const items = useStore(dock);
  useStore(moduleRevision);
  // A page can disappear with the plugin that added it.
  const pages = items.filter(pageExists);

  useEffect(() => {
    const subscription = BackHandler.addEventListener('hardwareBackPress', () => {
      if (goBack()) return true;
      const first = dock.get().find(pageExists);
      if (!first || nav.get().tab === first) return false;
      selectTab(first);
      return true;
    });
    return () => subscription.remove();
  }, []);

  useEffect(() => Keyboard.dismiss(), [tab, stack.length]);

  useEffect(() => {
    if (!pages.includes(tab) && pages[0]) selectTab(pages[0]);
  }, [pages, tab]);

  return (
    <View style={{flex: 1}}>
      <View style={{flex: 1, display: stack.length ? 'none' : 'flex'}}>
        {pages.filter(page => visited.includes(page)).map(page => (
          <View key={page} style={{flex: 1, display: page === tab ? 'flex' : 'none'}}>
            <Page page={page} />
          </View>
        ))}
        <Slot id="shell/dock" pages={pages} current={tab} />
      </View>
      {stack.map((route, index) => (
        <StackScreen key={route.key} route={route} covered={index < stack.length - 1} />
      ))}
    </View>
  );
}
