/** 阅读器：工具栏 */
import {useEffect, useState} from 'react';
import {FlatList, type GestureResponderEvent, Pressable, View} from 'react-native';
import {
  Area, aura, Button, type Chapter, Choices, type Comic, Icon, IconButton, ListItem, type ReaderSettings, Sheet, Switch, Text, useSafeAreaInsets, useTheme,
} from '@aura/sdk';

interface Props {
  comic: Comic; chapter: Chapter; chapters: Chapter[]; page: number; count: number; settings?: ReaderSettings;
  previous?: Chapter; next?: Chapter; onPage: (page: number) => void; onChapter: (chapter?: Chapter) => void;
}

function Seek({page, count, reversed, onPage}: {page: number; count: number; reversed: boolean; onPage: (page: number) => void}) {
  const {colors} = useTheme();
  const [width, setWidth] = useState(1);
  const [dragging, setDragging] = useState<number | null>(null);
  const shown = dragging ?? page;
  const at = (event: GestureResponderEvent) => {
    const ratio = Math.min(1, Math.max(0, event.nativeEvent.locationX / width));
    return Math.round((reversed ? 1 - ratio : ratio) * (count - 1));
  };
  const filled = count > 1 ? shown / (count - 1) : 1;
  return (
    <View style={{flexDirection: 'row', alignItems: 'center', gap: 12}}>
      <View
        accessibilityRole="adjustable"
        accessibilityLabel="页码"
        accessibilityValue={{min: 1, max: count, now: shown + 1}}
        accessibilityActions={[{name: 'increment'}, {name: 'decrement'}]}
        onAccessibilityAction={event => onPage(page + (event.nativeEvent.actionName === 'increment' ? 1 : -1))}
        onLayout={event => setWidth(event.nativeEvent.layout.width)}
        onStartShouldSetResponder={() => count > 1}
        onResponderGrant={event => setDragging(at(event))}
        onResponderMove={event => setDragging(at(event))}
        onResponderRelease={() => {
          if (dragging !== null) onPage(dragging);
          setDragging(null);
        }}
        onResponderTerminate={() => setDragging(null)}
        style={{flex: 1, height: 44, justifyContent: 'center'}}>
        <View pointerEvents="none" style={{height: 6, borderRadius: 3, overflow: 'hidden', flexDirection: reversed ? 'row-reverse' : 'row', backgroundColor: colors.surfaceContainerHighest}}>
          <View style={{width: `${filled * 100}%`, borderRadius: 3, backgroundColor: colors.primary}} />
        </View>
      </View>
      <Text variant="label" style={{fontVariant: ['tabular-nums']}}>{shown + 1} / {count}</Text>
    </View>
  );
}

function Brightness() {
  const {colors} = useTheme();
  const [value, setValue] = useState<number | null>(null);
  useEffect(() => {
    aura.storage.get<number | null>('reader-brightness', null).then(setValue);
  }, []);
  const set = (next: number | null) => {
    setValue(next);
    aura.storage.set('reader-brightness', next);
    aura.emit('reader.envChanged', {brightness: next});
    aura.call('window.configure', {brightness: next ?? -1}).catch(aura.log);
  };
  return (
    <View style={{paddingHorizontal: 16, paddingVertical: 8, gap: 6}}>
      <View style={{flexDirection: 'row', alignItems: 'center', gap: 8}}>
        <Text variant="body" style={{flex: 1}}>亮度</Text>
        {value !== null ? <Button kind="text" title="跟随系统" onPress={() => set(null)} /> : <Text variant="caption" color="primary">跟随系统</Text>}
      </View>
      <View style={{flexDirection: 'row', gap: 8}}>
        {[0.15, 0.4, 0.7, 1].map(level => (
          <Pressable
            key={level}
            accessibilityRole="button"
            accessibilityLabel={`亮度 ${Math.round(level * 100)}%`}
            onPress={() => set(level)}
            style={{
              flex: 1, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center',
              backgroundColor: value === level ? colors.primaryContainer : colors.surfaceContainerHigh,
            }}>
            <Icon name="brightness-medium" size={18} color={value === level ? 'onPrimaryContainer' : 'onSurfaceVariant'} />
          </Pressable>
        ))}
      </View>
    </View>
  );
}

const backgrounds: Array<[string, string]> = [['暖黑', '#151110'], ['纯黑', '#000000'], ['深灰', '#26282c']];

function ReaderBackground() {
  const {colors} = useTheme();
  const [value, setValue] = useState('#151110');
  useEffect(() => {
    aura.storage.get<string>('reader-background', '#151110').then(setValue);
  }, []);
  const set = (next: string) => {
    setValue(next);
    aura.storage.set('reader-background', next);
    aura.emit('reader.envChanged', {background: next});
  };
  return (
    <View style={{paddingHorizontal: 16, paddingVertical: 8, gap: 6}}>
      <Text variant="body">阅读背景</Text>
      <View style={{flexDirection: 'row', gap: 8}}>
        {backgrounds.map(([name, color]) => (
          <Pressable
            key={color}
            accessibilityRole="radio"
            accessibilityLabel={name}
            accessibilityState={{selected: value === color}}
            onPress={() => set(color)}
            style={{alignItems: 'center', gap: 4}}>
            <View style={{width: 40, height: 40, borderRadius: 20, backgroundColor: color, borderWidth: value === color ? 3 : 1, borderColor: value === color ? colors.primary : colors.outlineVariant}} />
            <Text variant="caption" color="onSurfaceVariant">{name}</Text>
          </Pressable>
        ))}
      </View>
    </View>
  );
}

export default function Toolbar({comic, chapter, chapters, page, count, settings, previous, next, onPage, onChapter}: Props) {
  const {colors} = useTheme();
  const {top, bottom} = useSafeAreaInsets();
  const [panel, setPanel] = useState<'chapters' | 'settings' | null>(null);
  const configure = (change: Partial<ReaderSettings>) => aura.call('reader.configure', change);

  return (
    <View pointerEvents="box-none" style={{position: 'absolute', top: 0, left: 0, right: 0, bottom: 0, justifyContent: 'space-between'}}>
      <View style={{paddingTop: top, paddingHorizontal: 4, flexDirection: 'row', alignItems: 'center', backgroundColor: colors.surfaceContainer}}>
        <IconButton icon="arrow-back" label="返回" onPress={aura.back} />
        <View style={{flex: 1, paddingVertical: 8}}>
          <Text variant="subtitle" numberOfLines={1}>{comic.title}</Text>
          {chapter.title ? <Text variant="caption" color="onSurfaceVariant" numberOfLines={1}>{chapter.title}</Text> : null}
        </View>
      </View>
      <View style={{paddingHorizontal: 16, paddingTop: 8, paddingBottom: bottom + 8, gap: 4, backgroundColor: colors.surfaceContainer}}>
        {count ? <Seek page={page} count={count} reversed={settings?.pageMode === 'rtl'} onPage={onPage} /> : null}
        <Area name="reader/extras" comic={comic} chapter={chapter} page={page} />
        <View style={{flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between'}}>
          <Button kind="text" title="上一话" disabled={!previous} onPress={() => onChapter(previous)} />
          <IconButton icon="format-list-bulleted" label="章节" disabled={!chapters.length} onPress={() => setPanel('chapters')} />
          <IconButton icon="tune" label="阅读设置" onPress={() => setPanel('settings')} />
          <Button kind="text" title="下一话" disabled={!next} onPress={() => onChapter(next)} />
        </View>
      </View>
      <Sheet visible={panel === 'chapters'} title="章节" onClose={() => setPanel(null)}>
        <FlatList
          data={chapters}
          keyExtractor={item => item.id}
          initialScrollIndex={Math.max(0, chapters.findIndex(item => item.id === chapter.id) - 2)}
          getItemLayout={(_, index) => ({length: 56, offset: 56 * index, index})}
          renderItem={({item}) => (
            <View style={{height: 56}}>
              <ListItem
                title={item.title || `第 ${item.index} 话`}
                trailing={item.id === chapter.id ? <Icon name="check" color="primary" /> : null}
                onPress={() => {
                  setPanel(null);
                  onChapter(item);
                }}
              />
            </View>
          )}
        />
      </Sheet>
      <Sheet visible={panel === 'settings'} title="阅读设置" onClose={() => setPanel(null)}>
        {settings ? (
          <>
            <Choices
              options={[{value: 'webtoon', title: '竖向滚动'}, {value: 'ltr', title: '从左到右'}, {value: 'rtl', title: '从右到左'}]}
              value={settings.pageMode}
              onChange={pageMode => void configure({pageMode})}
            />
            <ListItem title="音量键翻页" trailing={<Switch label="音量键翻页" value={settings.volumeKeys} onChange={volumeKeys => configure({volumeKeys})} />} />
            <Brightness />
            <ReaderBackground />
            {comic.source === 'jm' ? (
              <ListItem title="清理 JM 水印" trailing={<Switch label="清理 JM 水印" value={settings.removeWatermark} onChange={removeWatermark => configure({removeWatermark})} />} />
            ) : null}
          </>
        ) : null}
      </Sheet>
    </View>
  );
}
