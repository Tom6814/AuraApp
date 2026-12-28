/** 漫画阅读器 */
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {StatusBar, View} from 'react-native';
import {
  aura, type Chapter, type ChapterDetail, type Comic, type ComicDetail, Loading, Notice, PageView, type ReaderSettings, Slot, useAction, useEvent, useTheme,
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
    <View style={{flex: 1, backgroundColor: '#151110', justifyContent: 'center'}}>
      <StatusBar hidden={!toolbar} barStyle="light-content" />
      {pages && settings ? (
        <PageView
          chapterKey={current.id} pages={pages} initialPage={current.start} mode={settings.pageMode} removeWatermark={settings.removeWatermark}
          preloadPages={settings.preloadPages} jump={jump} onTap={tap} onPage={setPage}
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
    </View>
  );
}
