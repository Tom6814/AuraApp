import {type ReactNode, useCallback, useEffect, useRef, useState} from 'react';
import {
  ActivityIndicator,
  Animated,
  FlatList,
  KeyboardAvoidingView,
  Modal,
  Pressable,
  RefreshControl,
  ScrollView,
  type StyleProp,
  Switch as NativeSwitch,
  Text as NativeText,
  TextInput,
  type TextInputProps,
  type TextProps,
  type TextStyle,
  useWindowDimensions,
  View,
  type ViewStyle,
} from 'react-native';
import {useSafeAreaInsets} from 'react-native-safe-area-context';
import glyphs from '../assets/material-icons.json';
import {messageOf, record} from '../core/journal';
import {coverRatio} from '../core/text';
import {type ColorRole, useTheme} from '../core/theme';
import {showToast} from '../core/toast';
import AuraImage from '../specs/AuraImageNativeComponent';

const variants = {
  headline: {fontSize: 28, lineHeight: 36, fontWeight: '600'},
  title: {fontSize: 20, lineHeight: 28, fontWeight: '600'},
  subtitle: {fontSize: 16, lineHeight: 24, fontWeight: '600'},
  body: {fontSize: 15, lineHeight: 23},
  label: {fontSize: 14, lineHeight: 20, fontWeight: '500'},
  caption: {fontSize: 12, lineHeight: 17},
} satisfies Record<string, TextStyle>;

export type TextVariant = keyof typeof variants;

export function Text({variant = 'body', color = 'onSurface', style, ...props}: TextProps & {variant?: TextVariant; color?: ColorRole}) {
  const {colors} = useTheme();
  return <NativeText {...props} style={[variants[variant], {color: colors[color]}, style]} />;
}

/** `name` is any Material Icons name, e.g. `favorite` or `menu-book`. */
export function Icon({name, size = 24, color = 'onSurfaceVariant'}: {name: string; size?: number; color?: ColorRole}) {
  const {colors} = useTheme();
  const code = (glyphs as Record<string, number>)[name.replace(/_/g, '-')] ?? glyphs.help;
  return (
    <NativeText
      allowFontScaling={false}
      accessible={false}
      style={{fontFamily: 'MaterialIcons', fontSize: size, lineHeight: size, color: colors[color]}}>
      {String.fromCodePoint(code)}
    </NativeText>
  );
}

/** Runs a press handler, blocking repeats while it works and showing its error. */
function usePress(onPress?: () => unknown): [() => void, boolean] {
  const [busy, setBusy] = useState(false);
  const running = useRef(false);
  const mounted = useRef(true);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);
  const press = useCallback(async () => {
    if (running.current) return;
    running.current = true;
    try {
      const result = onPress?.();
      if (result instanceof Promise) {
        setBusy(true);
        await result;
      }
    } catch (error) {
      record('press', error);
      showToast(messageOf(error));
    } finally {
      running.current = false;
      if (mounted.current) setBusy(false);
    }
  }, [onPress]);
  return [press, busy];
}

export type ButtonKind = 'filled' | 'tonal' | 'outlined' | 'text';

export function Button({
  title, icon, kind = 'filled', danger, disabled, onPress, style,
}: {
  title: string; icon?: string; kind?: ButtonKind; danger?: boolean; disabled?: boolean;
  onPress?: () => unknown; style?: StyleProp<ViewStyle>;
}) {
  const {colors} = useTheme();
  const [press, busy] = usePress(onPress);
  const looks: Record<ButtonKind, [string, ColorRole]> = {
    filled: [danger ? colors.error : colors.primary, danger ? 'onError' : 'onPrimary'],
    tonal: [danger ? colors.errorContainer : colors.secondaryContainer, danger ? 'onErrorContainer' : 'onSecondaryContainer'],
    outlined: ['transparent', danger ? 'error' : 'primary'],
    text: ['transparent', danger ? 'error' : 'primary'],
  };
  const [backgroundColor, foreground] = looks[kind];
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{disabled: !!disabled, busy}}
      disabled={disabled || busy}
      onPress={press}
      android_ripple={{color: colors.outlineVariant}}
      style={[
        {
          minHeight: 44, paddingHorizontal: kind === 'text' ? 12 : 20, borderRadius: 22, overflow: 'hidden',
          flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8, backgroundColor,
          borderWidth: kind === 'outlined' ? 1 : 0, borderColor: colors.outline, opacity: disabled ? 0.4 : 1,
        },
        style,
      ]}>
      {busy ? <ActivityIndicator size="small" color={colors[foreground]} /> : icon ? <Icon name={icon} size={18} color={foreground} /> : null}
      <Text variant="label" color={foreground} numberOfLines={1}>{title}</Text>
    </Pressable>
  );
}

export function IconButton({
  icon, label, color, selected, disabled, onPress, size,
}: {
  icon: string; label: string; color?: ColorRole; selected?: boolean; disabled?: boolean; onPress?: () => unknown;
  /** Touch target stays at least 40 even for small icons; `size` shrinks the framed box, not below accessibility needs. */
  size?: number;
}) {
  const {colors} = useTheme();
  const [press, busy] = usePress(onPress);
  const box = size ? Math.max(36, size + 18) : 48;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{selected, disabled: !!disabled}}
      disabled={disabled || busy}
      onPress={press}
      android_ripple={{color: colors.outlineVariant, borderless: true, radius: 22}}
      style={{width: box, height: box, alignItems: 'center', justifyContent: 'center', opacity: disabled || busy ? 0.4 : 1}}>
      <Icon name={icon} size={size} color={color ?? (selected ? 'primary' : 'onSurfaceVariant')} />
    </Pressable>
  );
}

export function Chip({title, icon, selected, onPress}: {title: string; icon?: string; selected?: boolean; onPress?: () => unknown}) {
  const {colors, radius} = useTheme();
  const [press] = usePress(onPress);
  const color = selected ? 'onSecondaryContainer' : 'onSurfaceVariant';
  return (
    <Pressable
      accessibilityRole={onPress ? 'button' : undefined}
      accessibilityState={{selected}}
      disabled={!onPress}
      onPress={press}
      hitSlop={{top: 8, bottom: 8}}
      android_ripple={{color: colors.outlineVariant}}
      style={{
        height: 32, paddingHorizontal: 12, borderRadius: radius.small, overflow: 'hidden', flexDirection: 'row', alignItems: 'center', gap: 6,
        borderWidth: selected ? 0 : 1, borderColor: colors.outlineVariant, backgroundColor: selected ? colors.secondaryContainer : 'transparent',
      }}>
      {icon ? <Icon name={icon} size={16} color={color} /> : null}
      <Text variant="label" color={color} numberOfLines={1}>{title}</Text>
    </Pressable>
  );
}

/** A row of choices where one is active. */
export function Choices<T extends string>({
  options, value, onChange, style,
}: {
  options: {value: T; title: string}[]; value: T; onChange: (value: T) => void; style?: StyleProp<ViewStyle>;
}) {
  return (
    <ScrollView horizontal showsHorizontalScrollIndicator={false} style={[{flexGrow: 0}, style]} contentContainerStyle={{gap: 8, paddingHorizontal: 16}}>
      {options.map(option => (
        <Chip key={option.value} title={option.title} selected={option.value === value} onPress={() => onChange(option.value)} />
      ))}
    </ScrollView>
  );
}

export function Card({children, onPress, style}: {children: ReactNode; onPress?: () => unknown; style?: StyleProp<ViewStyle>}) {
  const {colors, radius} = useTheme();
  const [press] = usePress(onPress);
  return (
    <Pressable
      disabled={!onPress}
      onPress={press}
      android_ripple={{color: colors.outlineVariant}}
      style={[{padding: 16, borderRadius: radius.large, overflow: 'hidden', backgroundColor: colors.surfaceContainerLow}, style]}>
      {children}
    </Pressable>
  );
}

export function ListItem({
  title, subtitle, icon, leading, trailing, onPress,
}: {
  title: string; subtitle?: string | null; icon?: string; leading?: ReactNode; trailing?: ReactNode; onPress?: () => unknown;
}) {
  const {colors} = useTheme();
  const [press] = usePress(onPress);
  return (
    <Pressable
      accessibilityRole={onPress ? 'button' : undefined}
      disabled={!onPress}
      onPress={press}
      android_ripple={{color: colors.surfaceContainerHighest}}
      style={{minHeight: 56, paddingHorizontal: 16, paddingVertical: 10, flexDirection: 'row', alignItems: 'center', gap: 16}}>
      {leading ?? (icon ? <Icon name={icon} /> : null)}
      <View style={{flex: 1}}>
        <Text numberOfLines={2}>{title}</Text>
        {subtitle ? <Text variant="caption" color="onSurfaceVariant" numberOfLines={3}>{subtitle}</Text> : null}
      </View>
      {trailing}
    </Pressable>
  );
}

export function Switch({value, onChange, label}: {value: boolean; onChange: (value: boolean) => unknown; label: string}) {
  const {colors} = useTheme();
  return (
    <NativeSwitch
      accessibilityLabel={label}
      value={value}
      onValueChange={next => {
        Promise.resolve(onChange(next)).catch(error => showToast(messageOf(error)));
      }}
      trackColor={{true: colors.primary, false: colors.surfaceContainerHighest}}
      thumbColor={value ? colors.onPrimary : colors.outline}
    />
  );
}

export function TextField({label, error, style, ...props}: TextInputProps & {label?: string; error?: string | null}) {
  const {colors, radius} = useTheme();
  const [focused, setFocused] = useState(false);
  return (
    <View style={{gap: 6}}>
      {label ? <Text variant="label" color="onSurfaceVariant">{label}</Text> : null}
      <TextInput
        accessibilityLabel={label}
        placeholderTextColor={colors.outline}
        selectionColor={colors.primary}
        {...props}
        onFocus={event => {
          setFocused(true);
          props.onFocus?.(event);
        }}
        onBlur={event => {
          setFocused(false);
          props.onBlur?.(event);
        }}
        style={[
          {
            minHeight: 48, paddingHorizontal: 14, paddingVertical: 10, borderRadius: radius.medium, fontSize: 15, color: colors.onSurface,
            backgroundColor: colors.surfaceContainerHigh, borderWidth: 1,
            borderColor: error ? colors.error : focused ? colors.primary : 'transparent',
          },
          style,
        ]}
      />
      {error ? <Text variant="caption" color="error">{error}</Text> : null}
    </View>
  );
}

/** Any remote picture. `ratio` is width divided by height. */
export function Cover({uri, ratio = coverRatio, contain, style}: {uri?: string | null; ratio?: number; contain?: boolean; style?: StyleProp<ViewStyle>}) {
  const {colors, radius} = useTheme();
  const [failed, setFailed] = useState<string | null>(null);
  return (
    <View
      style={[
        {aspectRatio: ratio, borderRadius: radius.medium, overflow: 'hidden', backgroundColor: colors.surfaceContainerHighest, alignItems: 'center', justifyContent: 'center'},
        style,
      ]}>
      {uri && failed !== uri ? (
        <AuraImage
          uri={uri}
          resizeMode={contain ? 'contain' : 'cover'}
          onImageError={() => setFailed(uri)}
          style={{position: 'absolute', top: 0, left: 0, right: 0, bottom: 0}}
        />
      ) : (
        <Icon name="image" color="outline" />
      )}
    </View>
  );
}

export function TopBar({title, back, actions}: {title?: string; back?: () => void; actions?: ReactNode}) {
  const {top} = useSafeAreaInsets();
  return (
    <View style={{paddingTop: top, paddingHorizontal: 4, minHeight: 56 + top, flexDirection: 'row', alignItems: 'center'}}>
      {back ? <IconButton icon="arrow-back" label="返回" onPress={back} /> : null}
      <Text variant="title" numberOfLines={1} style={{flex: 1, marginLeft: back ? 4 : 12}}>{title}</Text>
      {actions}
    </View>
  );
}

/** A page with an optional top bar. Lists go inside with `scroll={false}`. */
export function Screen({
  title, back, actions, scroll = true, onRefresh, children,
}: {
  title?: string; back?: () => void; actions?: ReactNode; scroll?: boolean; onRefresh?: () => void; children: ReactNode;
}) {
  const {colors} = useTheme();
  const {bottom} = useSafeAreaInsets();
  return (
    <View style={{flex: 1, backgroundColor: colors.surface}}>
      {title !== undefined || back || actions ? <TopBar title={title} back={back} actions={actions} /> : null}
      <KeyboardAvoidingView behavior="padding" style={{flex: 1}}>
        {scroll ? (
          <ScrollView
            keyboardShouldPersistTaps="handled"
            contentContainerStyle={{paddingBottom: 24 + bottom}}
            refreshControl={onRefresh ? <RefreshControl refreshing={false} onRefresh={onRefresh} colors={[colors.primary]} /> : undefined}>
            {children}
          </ScrollView>
        ) : (
          children
        )}
      </KeyboardAvoidingView>
    </View>
  );
}

export function Section({title, action, children}: {title: string; action?: ReactNode; children: ReactNode}) {
  return (
    <View style={{marginTop: 20}}>
      <View style={{minHeight: 40, paddingLeft: 16, paddingRight: 8, flexDirection: 'row', alignItems: 'center'}}>
        <Text variant="subtitle" style={{flex: 1}}>{title}</Text>
        {action}
      </View>
      {children}
    </View>
  );
}

export function Loading({text}: {text?: string}) {
  const {colors} = useTheme();
  return (
    <View style={{padding: 32, alignItems: 'center', gap: 12}}>
      <ActivityIndicator color={colors.primary} />
      {text ? <Text variant="caption" color="onSurfaceVariant">{text}</Text> : null}
    </View>
  );
}

/** An empty or failed state with something to do about it. */
export function Notice({icon, title, text, action, onAction}: {icon?: string; title: string; text?: string | null; action?: string; onAction?: () => unknown}) {
  return (
    <View style={{paddingHorizontal: 32, paddingVertical: 40, alignItems: 'center', gap: 8}}>
      {icon ? <Icon name={icon} size={36} color="outline" /> : null}
      <Text variant="subtitle" style={{textAlign: 'center'}}>{title}</Text>
      {text ? <Text variant="body" color="onSurfaceVariant" style={{textAlign: 'center'}}>{text}</Text> : null}
      {action ? <Button kind="tonal" title={action} onPress={onAction} style={{marginTop: 8}} /> : null}
    </View>
  );
}

/** An endless grid. `minWidth` decides how many columns fit unless `columns` is given. */
export function Grid<T>({
  items, keyOf, render, columns, minWidth = 104, header, footer, onEnd, onRefresh,
}: {
  items: T[]; keyOf: (item: T) => string; render: (item: T) => ReactNode; columns?: number; minWidth?: number;
  header?: React.ReactElement | null; footer?: React.ReactElement | null; onEnd?: () => void; onRefresh?: () => void;
}) {
  const {width} = useWindowDimensions();
  const {colors} = useTheme();
  const {bottom} = useSafeAreaInsets();
  const count = columns ?? Math.max(2, Math.floor((width - 20) / (minWidth + 12)));
  return (
    <FlatList
      key={count}
      data={items}
      numColumns={count}
      keyExtractor={keyOf}
      keyboardShouldPersistTaps="handled"
      contentContainerStyle={{paddingBottom: 24 + bottom}}
      columnWrapperStyle={count > 1 ? {paddingHorizontal: 10} : undefined}
      renderItem={({item}) => <View style={{width: (width - 20) / count, padding: 6}}>{render(item)}</View>}
      ListHeaderComponent={header ?? undefined}
      ListFooterComponent={footer ?? undefined}
      onEndReached={onEnd}
      onEndReachedThreshold={0.8}
      initialNumToRender={12}
      windowSize={7}
      refreshControl={onRefresh ? <RefreshControl refreshing={false} onRefresh={onRefresh} colors={[colors.primary]} /> : undefined}
    />
  );
}

/** A panel that slides up from the bottom. */
export function Sheet({visible, title, onClose, children}: {visible: boolean; title?: string; onClose: () => void; children: ReactNode}) {
  const {colors, radius} = useTheme();
  const {bottom} = useSafeAreaInsets();
  const {height} = useWindowDimensions();
  const slide = useRef(new Animated.Value(1)).current;
  useEffect(() => {
    if (!visible) return;
    slide.setValue(1);
    Animated.timing(slide, {toValue: 0, duration: 220, useNativeDriver: true}).start();
  }, [visible, slide]);
  return (
    <Modal transparent statusBarTranslucent navigationBarTranslucent visible={visible} animationType="fade" onRequestClose={onClose}>
      <KeyboardAvoidingView behavior="padding" style={{flex: 1}}>
        <Pressable accessibilityLabel="关闭" onPress={onClose} style={{position: 'absolute', top: 0, bottom: 0, left: 0, right: 0, backgroundColor: '#00000066'}} />
        <Animated.View
          style={{
            marginTop: 'auto', maxHeight: height * 0.8, paddingTop: 12, paddingBottom: bottom + 12, backgroundColor: colors.surfaceContainerLow,
            borderTopLeftRadius: radius.large + 8, borderTopRightRadius: radius.large + 8,
            transform: [{translateY: slide.interpolate({inputRange: [0, 1], outputRange: [0, 320]})}],
          }}>
          <View style={{alignSelf: 'center', width: 32, height: 4, borderRadius: 2, backgroundColor: colors.outlineVariant}} />
          {title ? <Text variant="title" style={{paddingHorizontal: 20, paddingTop: 16, paddingBottom: 8}}>{title}</Text> : null}
          {children}
        </Animated.View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

/** Asks before something that cannot be undone. */
export function Confirm({
  visible, title, text, action, danger = true, onConfirm, onClose,
}: {
  visible: boolean; title: string; text?: string; action: string; danger?: boolean; onConfirm: () => unknown; onClose: () => void;
}) {
  return (
    <Sheet visible={visible} title={title} onClose={onClose}>
      <View style={{paddingHorizontal: 20, gap: 20}}>
        {text ? <Text color="onSurfaceVariant">{text}</Text> : null}
        <View style={{flexDirection: 'row', justifyContent: 'flex-end', gap: 8}}>
          <Button kind="text" title="取消" onPress={onClose} />
          <Button
            danger={danger}
            title={action}
            onPress={async () => {
              await onConfirm();
              onClose();
            }}
          />
        </View>
      </View>
    </Sheet>
  );
}
