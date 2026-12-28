import {argbFromHex, Hct, hexFromArgb, MaterialDynamicColors, SchemeTonalSpot} from '@material/material-color-utilities';
import {useColorScheme} from 'react-native';
import {call, emit, registerAction} from './actions';
import {readJson, writeJson} from './storage';
import {createStore, useStore} from './store';

const roles = {
  primary: MaterialDynamicColors.primary,
  onPrimary: MaterialDynamicColors.onPrimary,
  primaryContainer: MaterialDynamicColors.primaryContainer,
  onPrimaryContainer: MaterialDynamicColors.onPrimaryContainer,
  secondary: MaterialDynamicColors.secondary,
  onSecondary: MaterialDynamicColors.onSecondary,
  secondaryContainer: MaterialDynamicColors.secondaryContainer,
  onSecondaryContainer: MaterialDynamicColors.onSecondaryContainer,
  tertiary: MaterialDynamicColors.tertiary,
  onTertiary: MaterialDynamicColors.onTertiary,
  tertiaryContainer: MaterialDynamicColors.tertiaryContainer,
  onTertiaryContainer: MaterialDynamicColors.onTertiaryContainer,
  error: MaterialDynamicColors.error,
  onError: MaterialDynamicColors.onError,
  errorContainer: MaterialDynamicColors.errorContainer,
  onErrorContainer: MaterialDynamicColors.onErrorContainer,
  surface: MaterialDynamicColors.surface,
  onSurface: MaterialDynamicColors.onSurface,
  onSurfaceVariant: MaterialDynamicColors.onSurfaceVariant,
  surfaceContainerLowest: MaterialDynamicColors.surfaceContainerLowest,
  surfaceContainerLow: MaterialDynamicColors.surfaceContainerLow,
  surfaceContainer: MaterialDynamicColors.surfaceContainer,
  surfaceContainerHigh: MaterialDynamicColors.surfaceContainerHigh,
  surfaceContainerHighest: MaterialDynamicColors.surfaceContainerHighest,
  inverseSurface: MaterialDynamicColors.inverseSurface,
  inverseOnSurface: MaterialDynamicColors.inverseOnSurface,
  inversePrimary: MaterialDynamicColors.inversePrimary,
  outline: MaterialDynamicColors.outline,
  outlineVariant: MaterialDynamicColors.outlineVariant,
};

export type ColorRole = keyof typeof roles;
export type Colors = Record<ColorRole, string>;

export interface ThemeSettings {
  /** #RRGGBB, or `system` to follow the wallpaper on Android 12+. */
  seed: string;
  mode: 'system' | 'light' | 'dark';
  /** Multiplies every corner radius. */
  roundness: number;
  light: Partial<Colors>;
  dark: Partial<Colors>;
}

export interface Theme {
  dark: boolean;
  colors: Colors;
  radius: {small: number; medium: number; large: number; full: number};
}

export const themePresets = [
  {name: '暖纸', seed: '#8F5541'},
  {name: '蔷薇', seed: '#99465F'},
  {name: '抹茶', seed: '#5C7446'},
  {name: '雾蓝', seed: '#486A8A'},
  {name: '藤紫', seed: '#6E579C'},
  {name: '石墨', seed: '#535862'},
];

const defaults: ThemeSettings = {seed: '#8F5541', mode: 'system', roundness: 1, light: {}, dark: {}};
const HEX = /^#[0-9a-f]{6}$/i;

export const themeSettings = createStore<ThemeSettings>(defaults);
const systemSeed = createStore<string | null>(null);

function buildTheme(settings: ThemeSettings, wallpaper: string | null, dark: boolean): Theme {
  const seed = settings.seed === 'system' ? wallpaper ?? defaults.seed : settings.seed;
  const scheme = new SchemeTonalSpot(Hct.fromInt(argbFromHex(seed)), dark, 0);
  const colors = Object.fromEntries(
    Object.entries(roles).map(([role, color]) => [role, hexFromArgb(color.getArgb(scheme))]),
  ) as Colors;
  const scale = settings.roundness;
  return {
    dark,
    colors: {...colors, ...(dark ? settings.dark : settings.light)},
    radius: {small: 8 * scale, medium: 12 * scale, large: 20 * scale, full: 999},
  };
}

let cached: {settings: ThemeSettings; wallpaper: string | null; dark: boolean; theme: Theme} | null = null;

export function useTheme(): Theme {
  const settings = useStore(themeSettings);
  const wallpaper = useStore(systemSeed);
  const systemDark = useColorScheme() === 'dark';
  const dark = settings.mode === 'system' ? systemDark : settings.mode === 'dark';
  if (cached?.settings !== settings || cached.wallpaper !== wallpaper || cached.dark !== dark) {
    cached = {settings, wallpaper, dark, theme: buildTheme(settings, wallpaper, dark)};
  }
  return cached.theme;
}

function colorOverrides(value: unknown): Partial<Colors> {
  const result: Partial<Colors> = {};
  for (const [role, color] of Object.entries((value ?? {}) as Record<string, unknown>)) {
    if (!(role in roles)) throw new Error(`没有名为 ${role} 的颜色`);
    if (typeof color !== 'string' || !HEX.test(color)) throw new Error(`${role} 要写成 #RRGGBB`);
    result[role as ColorRole] = color;
  }
  return result;
}

export function parseTheme(patch: Partial<Record<keyof ThemeSettings, unknown>>, base: ThemeSettings): ThemeSettings {
  const next = {...base};
  if (patch.seed !== undefined) {
    if (typeof patch.seed !== 'string' || (patch.seed !== 'system' && !HEX.test(patch.seed))) {
      throw new Error('seed 要写成 #RRGGBB 或 system');
    }
    next.seed = patch.seed;
    // Overrides belong to the palette they were made for.
    next.light = {};
    next.dark = {};
  }
  if (patch.mode !== undefined) {
    if (!['system', 'light', 'dark'].includes(patch.mode as string)) throw new Error('mode 只能是 system、light 或 dark');
    next.mode = patch.mode as ThemeSettings['mode'];
  }
  if (patch.roundness !== undefined) next.roundness = Math.min(2, Math.max(0, Number(patch.roundness) || 0));
  if (patch.light !== undefined) next.light = colorOverrides(patch.light);
  if (patch.dark !== undefined) next.dark = colorOverrides(patch.dark);
  return next;
}

export async function loadTheme(): Promise<void> {
  registerAction({name: 'theme.get', description: '当前主题设置', effect: 'read', params: {}}, () => themeSettings.get());
  registerAction(
    {
      name: 'theme.set',
      description: '修改主题，只改传入的项，返回修改前的设置',
      effect: 'write',
      params: {
        'seed?': '主色 #RRGGBB，整套 Material 3 配色由它生成；system 跟随壁纸',
        'mode?': 'system / light / dark',
        'roundness?': '圆角倍率 0 到 2',
        'light?': '浅色下单独覆盖的颜色，如 {"surface":"#FFFFFF"}',
        'dark?': '深色下单独覆盖的颜色',
      },
    },
    async args => {
      const previous = themeSettings.get();
      themeSettings.set(parseTheme(args, previous));
      await writeJson('theme', themeSettings.get());
      emit('theme.changed', themeSettings.get());
      return previous;
    },
  );
  const [stored, wallpaper] = await Promise.all([
    readJson<Partial<ThemeSettings>>('theme', {}),
    call<string | null>('theme.systemColor').catch(() => null),
  ]);
  systemSeed.set(wallpaper);
  try {
    themeSettings.set(parseTheme(stored, defaults));
  } catch {
    themeSettings.set(defaults);
  }
}
