import type { ComponentType } from 'react';
import { useNavigate } from 'react-router';
import { useAsMember } from '@/entities/user';
import type { Answer, Tag } from '@/shared/api';
import { Button, Icon } from '@/shared/ui';
import { useReviews } from '../model/useReviews';
import styles from './Reviews.module.css';

/** 리뷰 쓰기와 내 기록도 쓰는 것. 그 화면을 옮기기 전이라 라우터가 옛 것을 넘긴다 (#304) */
export type ReviewParts = {
  answers: Record<Answer, string>;
  tags: Record<Tag, string>;
  Photos: ComponentType<{ ids: number[]; name: string }>;
};

type Props = { placeId: number; name: string; onReport: (target: { reviewId: number }) => void; parts: ReviewParts };

// 다녀온 사람들. 위치를 공개하지 않는 곳과 없어진 곳에는 그리지 않는다
export default function Reviews({ placeId, name, onReport, parts: { answers, tags, Photos } }: Props) {
  const { data, failed, busy, hasMore, loadMore } = useReviews(placeId);
  const asMember = useAsMember();
  const navigate = useNavigate();

  return (
    <section className={styles.reviews}>
      <div className={styles.head}>
        <h2>다녀온 사람들</h2>
        <Button onClick={() => asMember(() => navigate(`/places/${placeId}/review`))}>
          <Icon name="pencil" size={17} />
          방문 기록 남기기
        </Button>
      </div>
      {data && data.total > 0 && (
        <p className={styles.summary}>
          <span>
            평균 별점 <b>{data.average}점</b>
          </span>
          {(Object.keys(answers) as Answer[])
            .filter((a) => data.answers[a])
            .map((a) => (
              <span key={a}>
                {answers[a]} <b>{data.answers[a]}명</b>
              </span>
            ))}
        </p>
      )}
      {data?.total === 0 && (
        <p className={styles.empty}>
          <b>아직 다녀온 이야기가 없어요</b>
          다녀왔다면 지금 모습을 알려 주세요.
        </p>
      )}
      {data?.items.map((r) => (
        <article key={r.id}>
          <div className={styles.who}>
            <div>
              <b>{r.nickname}</b>
              <small>
                {r.visitedOn.replaceAll('-', '.')}
                {r.edited && ' · 수정됨'}
              </small>
            </div>
            <span className={styles.stars} role="img" aria-label={`5점 중 ${r.rating}점`}>
              {[1, 2, 3, 4, 5].map((n) => (
                <i key={n} data-on={n <= r.rating}>
                  <Icon name="star" size={16} stroke={1.5} />
                </i>
              ))}
            </span>
          </div>
          {r.content && <p>{r.content}</p>}
          <Photos ids={r.photos} name={`${r.nickname} 님의 ${name}`} />
          <div className={styles.foot}>
            <small>{[r.status && answers[r.status], ...r.works, ...r.tags.map((t) => tags[t])].filter(Boolean).join(' · ')}</small>
            {!r.mine && (
              <button type="button" aria-label={`${r.nickname} 님 리뷰 신고`} onClick={() => onReport({ reviewId: r.id })}>
                신고
              </button>
            )}
          </div>
        </article>
      ))}
      {failed && (
        <p role="alert" className={styles.error}>
          리뷰를 불러오지 못했어요.
        </p>
      )}
      {(failed || hasMore) && (
        <Button className={styles.more} aria-disabled={busy} onClick={loadMore}>
          {failed ? '다시 불러오기' : '리뷰 더 보기'}
        </Button>
      )}
    </section>
  );
}
