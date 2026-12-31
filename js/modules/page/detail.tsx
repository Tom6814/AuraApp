/** 漫画详情 */
import {Area, aura, type Comic, type ComicDetail, Loading, Notice, Screen, Slot, useAction} from '@aura/sdk';

export default function Detail({comic}: {comic: Comic}) {
  const {data: detail, error, loading, reload} = useAction<ComicDetail>('catalog.comic', {source: comic.source, id: comic.id}, 'accounts.changed');
  // Opened from history, `comic` may only have an id and a title.
  const summary = detail ? {...detail.summary, coverUrl: detail.summary.coverUrl ?? comic.coverUrl} : comic;
  return (
    <Screen title="" back={aura.back} onRefresh={reload}>
      <Slot id="detail/header" comic={summary} detail={detail} />
      <Slot id="detail/actions" comic={summary} detail={detail} onChanged={reload} />
      <Area name="detail/extras" comic={summary} detail={detail} />
      {detail ? <Slot id="detail/chapters" comic={summary} chapters={detail.chapters} /> : null}
      {loading && !detail ? <Loading /> : null}
      {error && !detail ? <Notice icon="cloud-off" title="详情没有取到" text={error} action="重试" onAction={reload} /> : null}
      <Slot id="detail/comments" comic={summary} />
    </Screen>
  );
}
