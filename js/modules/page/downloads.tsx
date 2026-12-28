/** 下载 */
import {useState} from 'react';
import {FlatList, View} from 'react-native';
import {aura, Confirm, Cover, type Download, IconButton, ListItem, Loading, Notice, Screen, useAction} from '@aura/sdk';

function describe(item: Download): string {
  const pages = item.pageCount ? `${item.doneCount} / ${item.pageCount} 页` : '';
  switch (item.status) {
    case 'done': return `已完成 · ${item.pageCount} 页`;
    case 'running': return `下载中 ${pages}`;
    case 'paused': return `已暂停 ${pages}`;
    case 'failed': return `没有下完 ${pages}：${item.error ?? '未知原因'}`;
    default: return item.error ? `等待重试 ${pages}` : `排队中 ${pages}`;
  }
}

export default function Downloads() {
  const {data} = useAction<Download[]>('downloads.list', {}, 'download.changed');
  const [removing, setRemoving] = useState<Download | null>(null);
  const open = (item: Download) =>
    aura.open('reader', {
      comic: {id: item.comicId, source: item.source, title: item.comicTitle, coverUrl: item.coverUrl, author: null, tags: []},
      chapterId: item.chapterId,
      chapters: data!
        .filter(other => other.source === item.source && other.comicId === item.comicId && other.status === 'done')
        .map(other => ({id: other.chapterId, title: other.chapterTitle, index: other.chapterIndex})),
    });
  return (
    <Screen title="下载" scroll={false}>
      <FlatList
        data={data ?? []}
        keyExtractor={item => item.key}
        ListEmptyComponent={data ? <Notice icon="download" title="还没有下载" text="在漫画详情页点下载，或长按某一话。下完后没有网络也能看。" /> : <Loading />}
        renderItem={({item}) => (
          <ListItem
            title={item.comicTitle}
            subtitle={`${item.chapterTitle || `第 ${item.chapterIndex} 话`}\n${describe(item)}`}
            leading={<Cover uri={item.coverUrl} style={{width: 48}} />}
            onPress={item.status === 'done' ? () => open(item) : undefined}
            trailing={
              <View style={{flexDirection: 'row'}}>
                {item.status === 'running' || item.status === 'queued' ? (
                  <IconButton icon="pause" label="暂停" onPress={() => aura.call('downloads.pause', {key: item.key})} />
                ) : item.status !== 'done' ? (
                  <IconButton icon="play-arrow" label="继续" onPress={() => aura.call('downloads.resume', {key: item.key})} />
                ) : null}
                <IconButton icon="delete-outline" label="删除" onPress={() => setRemoving(item)} />
              </View>
            }
          />
        )}
      />
      <Confirm
        visible={!!removing} title="删除这个下载？" text={removing ? `${removing.comicTitle} ${removing.chapterTitle}` : undefined} action="删除"
        onConfirm={() => aura.call('downloads.remove', {key: removing!.key})} onClose={() => setRemoving(null)}
      />
    </Screen>
  );
}
