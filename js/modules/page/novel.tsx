/** 小说详情 */
import {useEffect, useState} from 'react';
import {View} from 'react-native';
import {aura, Button, Cover, ListItem, Loading, Notice, type Novel, type NovelChapter, type NovelDetail, plainText, Screen, Section, Text, useAction} from '@aura/sdk';

export default function NovelPage({novel}: {novel: Novel}) {
  const {data: detail, error, loading, reload} = useAction<NovelDetail>('novels.get', {source: novel.source, id: novel.id});
  const [last, setLast] = useState<string | null>(null);
  const [exporting, setExporting] = useState('');
  const progress = useAction<unknown>('nav.current', {}, 'nav.changed').data;
  const summary = detail?.summary ?? novel;
  const chapters = detail?.chapters ?? [];

  useEffect(() => {
    aura.storage.get<string | null>(`novel-${novel.source}-${novel.id}`, null).then(setLast);
  }, [novel.id, novel.source, progress]);

  const read = (chapterId: string) => aura.open('novel-reader', {novel: summary, chapterId, chapters});
  const exportText = async () => {
    const parts: string[] = [summary.title];
    try {
      for (const [index, chapter] of chapters.entries()) {
        setExporting(`${index + 1} / ${chapters.length}`);
        const content = await aura.call<NovelChapter>('novels.chapter', {source: novel.source, id: chapter.id});
        parts.push(chapter.title, plainText(content.content));
      }
      await aura.call('files.share', {name: `${summary.title}.txt`, text: parts.join('\n\n')});
    } finally {
      setExporting('');
    }
  };

  return (
    <Screen title="" back={aura.back}>
      <View style={{paddingHorizontal: 16, gap: 16}}>
        <View style={{flexDirection: 'row', gap: 16}}>
          <Cover uri={summary.coverUrl ?? novel.coverUrl} style={{width: 112}} />
          <View style={{flex: 1, justifyContent: 'center', gap: 6}}>
            <Text selectable variant="title">{summary.title}</Text>
            {summary.author ? <Text variant="label" color="primary">{summary.author}</Text> : null}
            {summary.category ? <Text variant="caption" color="onSurfaceVariant">{summary.category}</Text> : null}
          </View>
        </View>
        {detail?.description ? <Text color="onSurfaceVariant">{plainText(detail.description)}</Text> : null}
        <View style={{flexDirection: 'row', gap: 8}}>
          <Button
            style={{flex: 1}} icon="menu-book" disabled={!chapters.length}
            title={last && chapters.some(item => item.id === last) ? '继续看' : '开始阅读'}
            onPress={() => read(chapters.find(item => item.id === last)?.id ?? chapters[0].id)}
          />
          <Button kind="outlined" title={exporting || '导出 TXT'} disabled={!chapters.length} onPress={exportText} />
        </View>
      </View>
      {chapters.length ? (
        <Section title={`章节 ${chapters.length}`}>
          {chapters.map(chapter => (
            <ListItem key={chapter.id} title={chapter.title || `第 ${chapter.index} 章`} subtitle={chapter.id === last ? '上次看到这里' : null} onPress={() => read(chapter.id)} />
          ))}
        </Section>
      ) : loading ? <Loading /> : <Notice icon="cloud-off" title="没有取到章节" text={error} action="重试" onAction={reload} />}
    </Screen>
  );
}
