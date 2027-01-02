import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { useCopyTrip } from '@/features/copy-trip';
import type { TripLog as Log } from '@/shared/api';
import { period, useNarrow } from '@/shared/lib';
import { Button, ButtonLink, NotFound, Notice } from '@/shared/ui';
import { placeCount, waitingText } from '../model/logView';
import { useTripLog } from '../model/useTripLog';
import Entry from './Entry';
import styles from './TripLog.module.css';

/** 이 폭부터는 담기를 화면 아래에 붙인다. TripLog.module.css의 폭과 같아야 한다 */
const NARROW = 700;

// 여행 기록. 일정에 담은 곳 가운데 리뷰를 쓴 곳이 모인다. 링크가 있으면 로그인하지 않아도 본다
export function TripLog() {
  const { key } = useParams();
  const path = `/api/logs/${encodeURIComponent(key!)}`;
  const { log, failure, retry } = useTripLog(path);

  if (failure === 'missing') return <NotFound />;
  // 다른 기록으로 옮기면 앞의 안내를 비우고 새로 시작한다
  if (log) return <Detail key={path} log={log} path={path} />;
  return (
    <div className={styles.page}>
      <title>여행 기록 | Re:There</title>
      <meta name="robots" content="noindex" />
      {failure ? (
        <Notice alert title="여행 기록을 불러오지 못했어요" action={<Button onClick={retry}>다시 불러오기</Button>}>
          잠시 뒤에 다시 시도해 주세요.
        </Notice>
      ) : (
        <p role="status" className={styles.wait}>
          불러오고 있어요.
        </p>
      )}
    </div>
  );
}

function Detail({ log, path }: { log: Log; path: string }) {
  const [copied, setCopied] = useState<{ text: string; error?: boolean }>();
  const narrow = useNarrow(NARROW);
  const [copyButton, copyDialog] = useCopyTrip(path);
  const { mine, reviews } = log;

  // 이 화면의 주소가 곧 기록 링크다
  const copyLink = () =>
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(location.origin + location.pathname))
      .then(
        () => setCopied({ text: '링크를 복사했어요. 받은 사람은 누구나 볼 수 있어요.' }),
        () => setCopied({ text: '복사하지 못했어요. 주소창의 주소를 복사해 주세요.', error: true }),
      );

  return (
    <div className={styles.page}>
      <title>{`${log.title} 기록 | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <header className={styles.top}>
        <p>{log.nickname && `${log.nickname} 님의 `}여행 기록</p>
        <h1>{log.title}</h1>
        {log.startDate && log.endDate && (
          <p>
            {period(log.startDate, log.endDate)}, {placeCount(reviews)}곳
          </p>
        )}
        <div className={styles.actions}>
          {!narrow && log.copyable && copyButton}
          <Button onClick={copyLink}>링크 복사</Button>
          {mine && <ButtonLink to={`/trips/${mine.tripId}`}>일정 보기</ButtonLink>}
        </div>
        <p role="status" className={styles.copied} data-error={copied?.error}>
          {copied?.text}
        </p>
      </header>

      {reviews.length > 0 ? (
        <div className={styles.entries}>
          {reviews.map((r, i) => (
            <Entry key={i} review={r} />
          ))}
        </div>
      ) : (
        <Notice title="아직 모인 기록이 없어요">
          {mine && '이 여행에 담은 곳의 리뷰를 쓰면 여기에 자동으로 모여요.'}
        </Notice>
      )}

      {mine && mine.waiting.length > 0 && (
        <section className={styles.waiting}>
          <div>
            <p>{waitingText(mine.waiting.map((w) => w.name))}</p>
            <Link
              to={`/places/${mine.waiting[0].placeId}/review?trip=${mine.tripId}`}
              aria-label={`${mine.waiting[0].name} 리뷰 쓰기`}
            >
              리뷰 쓰기
            </Link>
          </div>
          <small>이 안내는 나에게만 보여요. 기록에는 리뷰를 쓴 곳만 나와요.</small>
        </section>
      )}

      {narrow && log.copyable && <div className={styles.bar}>{copyButton}</div>}
      {copyDialog}
    </div>
  );
}
