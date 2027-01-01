/** 书架：历史和收藏 */
import {useState} from 'react';
import {Pressable, View} from 'react-native';
import {
  type AccountState, aura, Choices, type Comic, Confirm, Cover, formatTime, Grid, type History, IconButton, Loading, Notice, Screen, Slot, type SourceInfo, Text, useAction, usePages, useTheme,
} from '@aura/sdk';

function HistoryRow({item, onRemove}: {item: History; onRemove: () => void}) {
  const {colors} = useTheme();
  const comic: Comic = {id: item.comicId, source: item.source, title: item.comicTitle ?? '未命名漫画', coverUrl: item.coverUrl, author: null, tags: []};
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityHint="长按可以删除"
      onPress={() => aura.open('detail', {comic})}
      onLongPress={onRemove}
      style={{flexDirection: 'row', alignItems: 'center', gap: 14, paddingHorizontal: 10, paddingVertical: 4}}>
      <Cover uri={item.coverUrl} style={{width: 60}} />
      <View style={{flex: 1, gap: 3}}>
        <Text variant="subtitle" numberOfLines={2}>{comic.title}</Text>
        <Text variant="caption" color="onSurfaceVariant" numberOfLines={1}>
          {[item.chapterTitle, `第 ${item.pageIndex + 1} 页`, formatTime(item.updatedAt)].filter(Boolean).join(' · ')}
        </Text>
        <View style={{height: 3, borderRadius: 2, marginTop: 4, overflow: 'hidden', backgroundColor: colors.surfaceContainerHighest}}>
          <View style={{height: 3, width: `${item.progress * 100}%`, backgroundColor: colors.primary}} />
        </View>
      </View>
      <IconButton
        icon="close" label={`删除${comic.title}的记录`}
        onPress={onRemove}
      />
    </Pressable>
  );
}

function Favorites({source, header}: {source: SourceInfo; header: React.ReactElement}) {
  const {data: account, loading: checking} = useAction<AccountState>('accounts.state', {source: source.id}, 'accounts.changed');
  const linked = account?.canFavorite;
  const {items, loading, error, loadMore, reload} = usePages<Comic>('favorites.list', linked ? {source: source.id} : null);
  const footer = checking || loading ? <Loading /> : !linked ? (
    <Notice icon="lock-outline" title={`还没有登录${source.title}`} text="登录后可以看到账号里的收藏。" action="去登录" onAction={() => aura.open('accounts')} />
  ) : error ? <Notice icon="cloud-off" title="收藏没有取到" text={error} action="重试" onAction={reload} />
    : !items.length ? <Notice icon="favorite-border" title="还没有收藏" text="在漫画详情页点心形就会出现在这里。" /> : null;
  return (
    <Grid
      items={items} keyOf={item => item.id} header={header} footer={footer} onEnd={loadMore} onRefresh={reload}
      render={comic => <Slot id="component/comic-card" comic={comic} />}
    />
  );
}

export default function Library() {
  const [view, setView] = useState('history');
  const [removing, setRemoving] = useState<History | null>(null);
  const {data: history, loading, reload} = useAction<History[]>('history.list', {}, 'history.changed session.changed');
  const sources = useAction<SourceInfo[]>('sources.list', {}, 'sources.changed').data?.filter(item => item.account) ?? [];
  const source = sources.find(item => item.id === view);
  const header = (
    <Choices
      style={{marginBottom: 8}}
      options={[{value: 'history', title: '看过的'}, ...sources.map(item => ({value: item.id, title: `${item.title}收藏`}))]}
      value={view}
      onChange={setView}
    />
  );
  return (
    <Screen title="书架" scroll={false}>
      {source ? <Favorites key={source.id} source={source} header={header} /> : (
        <Grid
          columns={1} items={history ?? []} keyOf={item => `${item.source}:${item.comicId}`} header={header} onRefresh={reload}
          footer={history?.length ? null : loading ? <Loading /> : <Notice icon="history" title="还没有看过的漫画" action="去找一本" onAction={() => aura.call('nav.tab', {page: 'home'})} />}
          render={item => <HistoryRow item={item} onRemove={() => setRemoving(item)} />}
        />
      )}
      <Confirm
        visible={!!removing} title="删除这条记录？" text={removing?.comicTitle ?? undefined} action="删除"
        onConfirm={() => aura.call('history.remove', {source: removing!.source, comicId: removing!.comicId})}
        onClose={() => setRemoving(null)}
      />
    </Screen>
  );
}
