/** 详情页：封面、标题和简介 */
import {useState} from 'react';
import {Pressable, View} from 'react-native';
import {aura, Chip, type Comic, type ComicDetail, Cover, plainText, Text} from '@aura/sdk';

export default function Header({comic, detail}: {comic: Comic; detail?: ComicDetail}) {
  const [open, setOpen] = useState(false);
  const description = plainText(detail?.description ?? '');
  const search = (query: string) => aura.open('search', {source: comic.source, query});
  return (
    <View style={{paddingHorizontal: 16, gap: 16}}>
      <View style={{flexDirection: 'row', gap: 16}}>
        <Cover uri={comic.coverUrl} style={{width: 128}} />
        <View style={{flex: 1, gap: 6, justifyContent: 'center'}}>
          <Text selectable variant="title">{comic.title}</Text>
          {comic.author ? (
            <Text variant="label" color="primary" onPress={() => search(comic.author!)}>{comic.author}</Text>
          ) : null}
          {detail ? <Text variant="caption" color="onSurfaceVariant">共 {detail.chapters.length} 话</Text> : null}
        </View>
      </View>
      {description ? (
        <Pressable accessibilityRole="button" accessibilityLabel={open ? '收起简介' : '展开简介'} onPress={() => setOpen(!open)}>
          <Text color="onSurfaceVariant" numberOfLines={open ? undefined : 3}>{description}</Text>
        </Pressable>
      ) : null}
      {comic.tags.length ? (
        <View style={{flexDirection: 'row', flexWrap: 'wrap', gap: 8}}>
          {comic.tags.slice(0, open ? undefined : 8).map(tag => <Chip key={tag} title={tag} onPress={() => search(tag)} />)}
        </View>
      ) : null}
    </View>
  );
}
