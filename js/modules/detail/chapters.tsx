/** 详情页：章节列表 */
import {useState} from 'react';
import {Pressable, View} from 'react-native';
import {aura, Button, type Chapter, type Comic, type Download, type History, Icon, IconButton, Section, Text, useAction, useTheme} from '@aura/sdk';

const COLUMNS = 2;
const FIRST_SHOWN = 40;

export default function Chapters({comic, chapters}: {comic: Comic; chapters: Chapter[]}) {
  const {colors, radius} = useTheme();
  const [newestFirst, setNewestFirst] = useState(false);
  const [all, setAll] = useState(false);
  const {data: history} = useAction<History[]>('history.list', {}, 'history.changed');
  const {data: downloads} = useAction<Download[]>('downloads.list', {}, 'download.changed');
  const reading = history?.find(item => item.source === comic.source && item.comicId === comic.id)?.chapterId;
  const ordered = [...chapters].sort((a, b) => (newestFirst ? b.index - a.index : a.index - b.index));
  const shown = all ? ordered : ordered.slice(0, FIRST_SHOWN);
  const readingHidden = !all && reading != null && !shown.some(chapter => chapter.id === reading);

  return (
    <Section title={`章节 ${chapters.length}`} action={<Button kind="text" title={newestFirst ? '最新在前' : '最早在前'} onPress={() => setNewestFirst(!newestFirst)} />}>
      <View style={{flexDirection: 'row', flexWrap: 'wrap', paddingHorizontal: 12}}>
        {shown.map(chapter => {
          const download = downloads?.find(item => item.source === comic.source && item.comicId === comic.id && item.chapterId === chapter.id);
          const current = chapter.id === reading;
          return (
            <View key={chapter.id} style={{width: `${100 / COLUMNS}%`, padding: 4}}>
              <Pressable
                accessibilityRole="button"
                accessibilityLabel={chapter.title || `第 ${chapter.index} 话`}
                accessibilityHint="点按阅读，点右边图标下载"
                onPress={() => aura.open('reader', {comic, chapterId: chapter.id, chapters})}
                onLongPress={async () => {
                  await aura.call('downloads.add', {comic, chapters: [chapter]});
                  aura.toast('已加入下载');
                }}
                android_ripple={{color: colors.outlineVariant}}
                style={{
                  minHeight: 48, paddingHorizontal: 12, paddingVertical: 8, borderRadius: radius.medium, overflow: 'hidden', flexDirection: 'row', alignItems: 'center', gap: 6,
                  backgroundColor: current ? colors.secondaryContainer : colors.surfaceContainer,
                }}>
                <Text variant="label" color={current ? 'onSecondaryContainer' : 'onSurface'} numberOfLines={2} style={{flex: 1}}>
                  {chapter.title || `第 ${chapter.index} 话`}
                </Text>
                {download ? (
                  <Icon name={download.status === 'done' ? 'download-done' : 'downloading'} size={16} color={download.status === 'failed' ? 'error' : 'primary'} />
                ) : (
                  <IconButton
                    icon="download" size={18} label={`下载${chapter.title || `第 ${chapter.index} 话`}`}
                    onPress={async () => {
                      await aura.call('downloads.add', {comic, chapters: [chapter]});
                      aura.toast('已加入下载');
                    }}
                  />
                )}
              </Pressable>
            </View>
          );
        })}
      </View>
      {readingHidden ? (
        <Button kind="text" icon="menu-book" title="定位到在读的那一话" onPress={() => setAll(true)} style={{alignSelf: 'center'}} />
      ) : null}
      {shown.length < ordered.length ? (
        <Button kind="text" title={`显示全部 ${ordered.length} 话`} onPress={() => setAll(true)} style={{alignSelf: 'center'}} />
      ) : null}
    </Section>
  );
}
