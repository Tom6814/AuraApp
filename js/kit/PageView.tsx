import {useMemo} from 'react';
import type {StyleProp, ViewStyle} from 'react-native';
import type {ChapterPage, PageMode} from '../core/types';
import AuraReader from '../specs/AuraReaderNativeComponent';

/** The native reading surface: decoding, zoom and paging. Everything around it is ordinary UI. */
export function PageView({
  chapterKey, pages, initialPage = 0, mode, removeWatermark = false, preloadPages = 3, jump, onTap, onPage, style, background,
}: {
  /** Changes when another chapter is shown. */
  chapterKey: string;
  pages: ChapterPage[];
  initialPage?: number;
  mode: PageMode;
  removeWatermark?: boolean;
  preloadPages?: number;
  /** Set a new `nonce` for every jump. */
  jump?: {page: number; nonce: number};
  background?: string;
  /** Position of the tap, from 0 to 1. */
  onTap?: (position: {x: number; y: number}) => void;
  onPage?: (page: number) => void;
  style?: StyleProp<ViewStyle>;
}) {
  const document = useMemo(
    () => JSON.stringify({key: chapterKey, pages, initialPage, mode, removeWatermark, preloadPages}),
    [chapterKey, pages, initialPage, mode, removeWatermark, preloadPages],
  );
  return (
    <AuraReader
      document={document}
      readerBackground={background}
      jump={jump && JSON.stringify(jump)}
      onReaderTap={event => onTap?.(event.nativeEvent)}
      onReaderPage={event => onPage?.(event.nativeEvent.page)}
      style={[{flex: 1}, style]}
    />
  );
}
