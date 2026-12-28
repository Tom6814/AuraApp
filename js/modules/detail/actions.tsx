/** 详情页：开始阅读、收藏和下载 */
import {View} from 'react-native';
import {type AccountState, aura, Button, type Comic, type ComicDetail, type History, IconButton, useAction} from '@aura/sdk';

export default function Actions({comic, detail, onChanged}: {comic: Comic; detail?: ComicDetail; onChanged: () => void}) {
  const {data: history} = useAction<History[]>('history.list', {}, 'history.changed');
  const {data: account} = useAction<AccountState>('accounts.state', {source: comic.source}, 'accounts.changed');
  const last = history?.find(item => item.source === comic.source && item.comicId === comic.id && item.chapterId);
  const chapters = detail?.chapters ?? [];
  const first = chapters.reduce((lowest, chapter) => (chapter.index < lowest.index ? chapter : lowest), chapters[0]);

  return (
    <View style={{flexDirection: 'row', alignItems: 'center', gap: 4, paddingHorizontal: 16, paddingTop: 20}}>
      <Button
        icon="menu-book"
        title={last ? `继续看${last.chapterTitle ? ` ${last.chapterTitle}` : ''} · 第 ${last.pageIndex + 1} 页` : '开始阅读'}
        disabled={!last && !first}
        style={{flex: 1}}
        onPress={() =>
          aura.open('reader', {comic, chapterId: last?.chapterId ?? first.id, page: last?.pageIndex ?? 0, chapters})
        }
      />
      {account?.canFavorite && detail ? (
        <IconButton
          icon={detail.isFavorite ? 'favorite' : 'favorite-border'}
          label={detail.isFavorite ? '取消收藏' : '收藏'}
          selected={!!detail.isFavorite}
          onPress={async () => {
            await aura.call('favorites.set', {source: comic.source, id: comic.id, favorite: !detail.isFavorite});
            onChanged();
          }}
        />
      ) : null}
      <IconButton
        icon="download"
        label="下载全部章节"
        disabled={!chapters.length}
        onPress={async () => {
          await aura.call('downloads.add', {comic, chapters});
          aura.toast(`已加入下载：${chapters.length} 话`);
        }}
      />
    </View>
  );
}
