/** 首页：继续阅读 */
import {Pressable, View} from 'react-native';
import {aura, Cover, type History, Icon, Text, useAction, useTheme} from '@aura/sdk';

export default function Continue() {
  const {colors, radius} = useTheme();
  const {data} = useAction<History[]>('history.list', {}, 'history.changed session.changed');
  const last = data?.[0];
  if (!last) return null;
  const comic = {id: last.comicId, source: last.source, title: last.comicTitle ?? '未命名漫画', coverUrl: last.coverUrl, author: null, tags: []};
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`继续阅读 ${comic.title}`}
      onPress={() =>
        last.chapterId
          ? aura.open('reader', {comic, chapterId: last.chapterId, page: last.pageIndex})
          : aura.open('detail', {comic})
      }
      style={{marginHorizontal: 16, marginTop: 12, padding: 12, borderRadius: radius.large, flexDirection: 'row', alignItems: 'center', gap: 14, backgroundColor: colors.primaryContainer}}>
      <Cover uri={last.coverUrl} style={{width: 52}} />
      <View style={{flex: 1, gap: 2}}>
        <Text variant="subtitle" color="onPrimaryContainer" numberOfLines={1}>{comic.title}</Text>
        <Text variant="caption" color="onPrimaryContainer" numberOfLines={1}>
          {last.chapterTitle || '接着看'} · 第 {last.pageIndex + 1} 页
        </Text>
      </View>
      <Icon name="play-arrow" size={28} color="onPrimaryContainer" />
    </Pressable>
  );
}
