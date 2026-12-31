import {useEffect, useRef, useState} from 'react';
import {Animated, View} from 'react-native';
import {useSafeAreaInsets} from 'react-native-safe-area-context';
import {agent, applyDrafts, dismissDrafts} from '../core/agent';
import {useStore} from '../core/store';
import {useTheme} from '../core/theme';
import {toast} from '../core/toast';
import {Button, Text} from '../kit';

export function Toast() {
  const {colors, radius} = useTheme();
  const {bottom} = useSafeAreaInsets();
  const current = useStore(toast);
  const [visible, setVisible] = useState(false);
  const opacity = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    if (!current) return;
    setVisible(true);
    Animated.timing(opacity, {toValue: 1, duration: 150, useNativeDriver: true}).start();
    const timer = setTimeout(() => {
      Animated.timing(opacity, {toValue: 0, duration: 200, useNativeDriver: true}).start(() => setVisible(false));
    }, Math.max(2200, current.text.length * 110));
    return () => clearTimeout(timer);
  }, [current, opacity]);

  if (!visible || !current) return null;
  return (
    <Animated.View
      pointerEvents="none"
      accessibilityLiveRegion="polite"
      style={{
        position: 'absolute', left: 16, right: 16, bottom: bottom + 92, paddingHorizontal: 16, paddingVertical: 14,
        borderRadius: radius.small, backgroundColor: colors.inverseSurface, opacity,
      }}>
      <Text color="inverseOnSurface" numberOfLines={4}>{current.text}</Text>
    </Animated.View>
  );
}

/** Stays on top of every page while a change is being previewed, outside the reach of that change. */
export function PreviewBar() {
  const {colors, radius} = useTheme();
  const {top} = useSafeAreaInsets();
  const message = useStore(agent).messages.find(item => item.draftState === 'preview');
  if (!message) return null;
  return (
    <View
      style={{
        position: 'absolute', top: top + 8, left: 12, right: 12, paddingLeft: 16, paddingRight: 6, minHeight: 56, elevation: 6,
        flexDirection: 'row', alignItems: 'center', borderRadius: radius.large, backgroundColor: colors.tertiaryContainer,
      }}>
      <Text variant="label" color="onTertiaryContainer" numberOfLines={2} style={{flex: 1}}>
        预览中：{message.drafts?.map(draft => draft.title).join('、')}
      </Text>
      <Button kind="text" title="撤销" onPress={() => dismissDrafts(message)} />
      <Button title="应用" onPress={() => applyDrafts(message)} />
    </View>
  );
}
