/** 漫画阅读器 */
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {Pressable, StatusBar, View} from 'react-native';
import {
  aura, type Chapter, type ChapterDetail, type Comic, type ComicDetail, Icon, Loading, Notice, PageView, type ReaderSettings, Slot, Text, useAction, useEvent, useTheme,
} from '@aura/sdk';

export default function Reader({comic, chapterId, page: startPage = 0, chapters: given}: {
  comic: Comic; chapterId: string; page?: number; chapters?: Chapter[];
}) {
  const {dark} = useTheme();
  const [current, setCurrent] = useState({id: chapterId, start: startPage});
  const [page, setPage] = useState(startPage);
  const [toolbar, setToolbar] = useState(false);
  const [jump, setJump] = useState<{page: number; nonce: number}>();
  const settings = useAction<ReaderSettings>('reader.settings', {}, 'reader.settingsChanged').data;
  const detail = useAction<ComicDetail>('catalog.comic', given?.length ? null : {source: comic.source, id: comic.id}).data;
  const {data: content, error, reload} = useAction<ChapterDetail>('catalog.chapter', {source: comic.source, id: current.id, comicId: comic.id});

  const chapters = useMemo(() => [...(given?.length ? given : detail?.chapters ?? [])].sort((a, b) => a.index - b.index), [given, detail]);
  const position = chapters.findIndex(item => item.id === current.id);
  const chapter: Chapter = chapters[position] ?? {id: current.id, title: content?.title ?? '', index: 0};
  const pages = content?.pages;
  const count = pages?.length ?? 0;

  // Leaving within the delay must still save, so the latest progress lives outside the timer.
  const unsaved = useRef<(() => void) | null>(null);
  useEffect(() => {
    if (!count) return;
    unsaved.current = () => {
      unsaved.current = null;
      aura.call('history.save', {
        source: comic.source, comicId: comic.id, comicTitle: comic.title, coverUrl: comic.coverUrl ?? detail?.summary.coverUrl,
        chapterId: chapter.id, chapterTitle: chapter.title, chapterIndex: chapter.index, pageIndex: page, progress: (page + 1) / count,
      }).catch(aura.log);
    };
    const timer = setTimeout(() => unsaved.current?.(), 1200);
    return () => clearTimeout(timer);
  }, [page, count, chapter.id]);
  useEffect(() => () => unsaved.current?.(), []);

  useEffect(() => {
    aura.call('window.configure', {immersive: !toolbar, lightBars: false}).catch(aura.log);
  }, [toolbar]);
  useEffect(() => {
    aura.call('window.configure', {keepAwake: true, volumeKeys: !!settings?.volumeKeys}).catch(aura.log);
  }, [settings?.volumeKeys]);
  const [readerEnv, setReaderEnv] = useState<{brightness: number | null; background: string}>({brightness: null, background: '#151110'});
  useEffect(() => {
    Promise.all([
      aura.storage.get<number | null>('reader-brightness', null),
      aura.storage.get<string>('reader-background', '#151110'),
    ]).then(([b, bg]) => setReaderEnv({brightness: b, background: bg}));
    return aura.on('reader.envChanged', env => setReaderEnv(previous => ({...previous, ...env})));
  }, []);
  useEffect(() => {
    aura.call('window.configure', {brightness: readerEnv.brightness ?? -1}).catch(aura.log);
  }, [readerEnv.brightness]);
  useEffect(() => () => {
    aura.call('window.configure', {brightness: -1}).catch(aura.log);
  }, []);
  const [guide, setGuide] = useState(false);
  useEffect(() => {
    if (settings) aura.storage.get('reader-guide-shown', false).then(shown => setGuide(!shown));
  }, [!!settings]);
  const dismissGuide = () => {
    setGuide(false);
    aura.storage.set('reader-guide-shown', true);
  };
  useEffect(() => () => {
    aura.call('window.configure', {immersive: false, keepAwake: false, volumeKeys: false, lightBars: !dark}).catch(aura.log);
  }, []);

  const goTo = useCallback((target: number) => setJump(last => ({page: target, nonce: (last?.nonce ?? 0) + 1})), []);
  const openChapter = (next?: Chapter) => {
    if (!next) return;
    unsaved.current?.();
    setPage(0);
    setJump(undefined);
    setCurrent({id: next.id, start: 0});
  };
  const turn = (step: number) => {
    const target = page + step;
    if (target >= 0 && target < count) goTo(target);
    else if (target >= count) {
      if (chapters[position + 1]) openChapter(chapters[position + 1]);
      else aura.toast('已经是最后一页了');
    }
  };
  useEvent('reader.volumeKey', ({direction}) => turn(direction));

  const tap = ({x}: {x: number}) => {
    if (toolbar || settings?.pageMode === 'webtoon' || (x > 0.3 && x < 0.7)) setToolbar(!toolbar);
    else turn((x > 0.5) === (settings?.pageMode === 'ltr') ? 1 : -1);
  };

  return (
    <View style={{flex: 1, backgroundColor: readerEnv.background, justifyContent: 'center'}}>
      <StatusBar hidden={!toolbar} barStyle="light-content" />
      {pages && settings ? (
        <PageView
          chapterKey={current.id} pages={pages} initialPage={current.start} mode={settings.pageMode} removeWatermark={settings.removeWatermark}
          preloadPages={settings.preloadPages} jump={jump} onTap={tap} onPage={setPage} background={readerEnv.background}
        />
      ) : error ? (
        <Notice icon="cloud-off" title="这一话暂时打不开" text={error} action="重试" onAction={reload} />
      ) : (
        <Loading />
      )}
      {toolbar || !pages ? (
        <Slot
          id="reader/toolbar" comic={comic} chapter={chapter} chapters={chapters} page={page} count={count} settings={settings}
          previous={chapters[position - 1]} next={position >= 0 ? chapters[position + 1] : undefined} onPage={goTo} onChapter={openChapter}
        />
      ) : null}
      {guide && pages && settings?.pageMode !== 'webtoon' ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="知道了"
          onPress={dismissGuide}
          style={{position: 'absolute', top: 0, left: 0, right: 0, bottom: 0, flexDirection: 'row', backgroundColor: 'rgba(0,0,0,0.55)'}}>
          <View style={{flex: 3, alignItems: 'center', justifyContent: 'center', gap: 8}}>
            <Icon name="chevron-left" size={40} color="surfaceContainerLowest" />
            <Text color="surfaceContainerLowest">{settings?.pageMode === 'rtl' ? '下一页' : '上一页'}</Text>
          </View>
          <View style={{flex: 4, alignItems: 'center', justifyContent: 'center', gap: 8}}>
            <Icon name="touch-app" size={36} color="surfaceContainerLowest" />
            <Text color="surfaceContainerLowest">菜单</Text>
            <Text variant="caption" color="surfaceContainerLowest">点任意处继续</Text>
          </View>
          <View style={{flex: 3, alignItems: 'center', justifyContent: 'center', gap: 8}}>
            <Icon name="chevron-right" size={40} color="surfaceContainerLowest" />
            <Text color="surfaceContainerLowest">{settings?.pageMode === 'rtl' ? '上一页' : '下一页'}</Text>
          </View>
        </Pressable>
      ) : null}
    </View>
  );
}
