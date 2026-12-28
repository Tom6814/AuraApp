/** 小说阅读器 */
import {useEffect, useMemo, useRef, useState} from 'react';
import {FlatList, View} from 'react-native';
import {aura, Button, type Chapter, IconButton, Loading, Notice, type Novel, type NovelChapter, plainText, Screen, Text, useAction, useSafeAreaInsets} from '@aura/sdk';

export default function NovelReader({novel, chapterId, chapters}: {novel: Novel; chapterId: string; chapters: Chapter[]}) {
  const [current, setCurrent] = useState(chapterId);
  const [size, setSize] = useState(18);
  const {bottom} = useSafeAreaInsets();
  const list = useRef<FlatList<string>>(null);
  const position = chapters.findIndex(item => item.id === current);
  const {data, error, reload} = useAction<NovelChapter>('novels.chapter', {source: novel.source, id: current});
  const paragraphs = useMemo(() => plainText(data?.content ?? '').split(/\n+/).filter(line => line.trim()), [data]);

  useEffect(() => {
    aura.storage.get('novel-size', 18).then(setSize);
  }, []);
  useEffect(() => {
    aura.storage.set(`novel-${novel.source}-${novel.id}`, current).catch(aura.log);
    list.current?.scrollToOffset({offset: 0, animated: false});
  }, [current]);

  const resize = (change: number) => {
    const next = Math.min(30, Math.max(13, size + change));
    setSize(next);
    aura.storage.set('novel-size', next).catch(aura.log);
  };

  return (
    <Screen
      title={chapters[position]?.title || data?.title || novel.title}
      back={aura.back}
      scroll={false}
      actions={
        <>
          <IconButton icon="text-decrease" label="缩小文字" onPress={() => resize(-1)} />
          <IconButton icon="text-increase" label="放大文字" onPress={() => resize(1)} />
        </>
      }>
      {data ? (
        <FlatList
          ref={list}
          data={paragraphs}
          keyExtractor={(_, index) => String(index)}
          contentContainerStyle={{paddingHorizontal: 22, paddingTop: 8, paddingBottom: bottom + 32}}
          renderItem={({item}) => <Text selectable style={{fontSize: size, lineHeight: size * 1.8, marginBottom: size * 0.7}}>{item.trim()}</Text>}
          ListFooterComponent={
            <View style={{flexDirection: 'row', justifyContent: 'space-between', paddingTop: 16}}>
              <Button kind="tonal" title="上一章" disabled={position <= 0} onPress={() => setCurrent(chapters[position - 1].id)} />
              <Button kind="tonal" title="下一章" disabled={position < 0 || position >= chapters.length - 1} onPress={() => setCurrent(chapters[position + 1].id)} />
            </View>
          }
        />
      ) : error ? <Notice icon="cloud-off" title="这一章暂时打不开" text={error} action="重试" onAction={reload} /> : <Loading />}
    </Screen>
  );
}
