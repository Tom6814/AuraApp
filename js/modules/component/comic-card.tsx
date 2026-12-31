/** 漫画卡片：封面和标题 */
import {Pressable} from 'react-native';
import {aura, type Comic, Cover, Text} from '@aura/sdk';

export default function ComicCard({comic, width}: {comic: Comic; width?: number}) {
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={comic.title} onPress={() => aura.open('detail', {comic})} style={{width, gap: 6}}>
      <Cover uri={comic.coverUrl} />
      <Text variant="caption" numberOfLines={2} style={{minHeight: 34}}>{comic.title}</Text>
    </Pressable>
  );
}
