import {createAura} from '../core/aura';
import {createSdk} from './create';

export type * from '../core/types';
export type {Colors, Theme} from '../core/theme';
export type {ChatMessage, Draft} from '../core/agent';
export type {PluginState} from '../core/plugins';
export type {Aura} from '../core/aura';
export * from '../kit';
export {Mascot} from '../kit/Mascot';
export {PageView} from '../kit/PageView';
export {useSafeAreaInsets} from 'react-native-safe-area-context';
export {Area} from '../core/areas';
export {Slot} from '../core/Slot';
export {useAction, useEvent, usePages} from '../core/hooks';
export {useTheme} from '../core/theme';
export {coverRatio, formatTime, plainText} from '../core/text';

/** Used by the built-in modules. Runtime modules get their own, limited to what they may do. */
export const aura = createAura({owner: 'app'});
export {createSdk};
