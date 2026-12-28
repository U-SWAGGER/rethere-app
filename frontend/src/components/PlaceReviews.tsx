import { useEffect, useState } from 'react';
import { api } from '../api';
import type { PlaceReviews as Reviews } from '../api';
import { ANSWERS, TAGS } from '../review';
import type { Answer } from '../review';
import Photos from './Photos';
import { useReport } from './ReportDialog';
import WriteReview from './WriteReview';

// 장소 상세의 "다녀온 사람들". 위치를 공개하지 않는 곳에서는 부르지 않는다.
export default function PlaceReviews({ placeId, name }: { placeId: number; name: string }) {
  const [data, setData] = useState<Reviews>();
  const [page, setPage] = useState(1);
  const [failed, setFailed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [report, reportDialog] = useReport();

  const load = async (next: number) => {
    if (busy) return;
    setBusy(true);
    setFailed(false);
    try {
      const got = await api<Reviews>(`/api/places/${placeId}/reviews?page=${next}`);
      // 그사이 새 리뷰가 올라오면 앞에서 본 것이 다음 쪽에 또 온다
      setData((old) => ({
        ...got,
        items: [...(old?.items ?? []), ...got.items.filter((r) => !old?.items.some((o) => o.id === r.id))],
      }));
      setPage(next);
    } catch {
      setFailed(true);
    } finally {
      setBusy(false);
    }
  };
  useEffect(() => void load(1), []);

  return (
    <section className="pl-sec">
      <div className="pl-h">
        <h2>다녀온 사람들</h2>
        <WriteReview placeId={placeId} />
      </div>
      {data && (
        <div className="pl-rv">
          {data.items.map((r) => (
            <article key={r.id}>
              <div className="pl-rh">
                <p>
                  <b>{r.nickname}</b> · {r.visitedOn.replaceAll('-', '.')}
                  {r.edited && ' · 수정됨'}
                </p>
                {!r.mine && (
                  <button type="button" aria-label={`${r.nickname} 님 리뷰 신고`} onClick={() => report({ reviewId: r.id })}>
                    신고
                  </button>
                )}
              </div>
              <p className="cap">
                {[`5점 중 ${r.rating}점`, r.status && ANSWERS[r.status], ...r.works, ...r.tags.map((t) => TAGS[t])]
                  .filter(Boolean)
                  .join(' · ')}
              </p>
              {r.content && <p>{r.content}</p>}
              <Photos ids={r.photos} name={`${r.nickname} 님의 ${name}`} />
            </article>
          ))}
          {data.total === 0 && (
            <article>
              <p>
                <b>아직 다녀온 이야기가 없어요</b>
              </p>
              <p>다녀왔다면 지금 모습을 알려 주세요.</p>
            </article>
          )}
        </div>
      )}
      {data && data.total > 0 && (
        <p className="pl-votes">
          <span>
            평균 별점 <b>{data.average}점</b>
          </span>
          {(Object.keys(ANSWERS) as Answer[])
            .filter((a) => data.answers[a])
            .map((a) => (
              <span key={a}>
                {ANSWERS[a]} <b>{data.answers[a]}명</b>
              </span>
            ))}
        </p>
      )}
      {failed && (
        <p role="alert" className="bad">
          리뷰를 불러오지 못했어요.
        </p>
      )}
      {(failed || (data && page * 10 < data.total)) && (
        <button type="button" className="pl-more" aria-disabled={busy} onClick={() => load(data ? page + 1 : 1)}>
          {failed ? '다시 불러오기' : '리뷰 더 보기'}
        </button>
      )}
      {reportDialog}
    </section>
  );
}
