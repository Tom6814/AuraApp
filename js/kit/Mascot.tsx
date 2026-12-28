import type {StyleProp, ViewStyle} from 'react-native';
import AuraMascot from '../specs/AuraMascotNativeComponent';

/** The animated character. Draws continuously, so keep it off pages people read on. */
export function Mascot({speaking = 0, style}: {speaking?: number; style?: StyleProp<ViewStyle>}) {
  return <AuraMascot speaking={speaking} style={style} />;
}
