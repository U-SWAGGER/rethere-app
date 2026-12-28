import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api, ApiError } from '../api';
import type { TripLog as Log } from '../api';
import { area } from '../area';
import { useAuth } from '../auth';
import CopyTrip from '../components/CopyTrip';
import { period, weekday } from '../dates';
import { ANSWERS, TAGS } from '../review';
import Photos, { Photo } from '../components/Photos';
import NotFound from './NotFound';

// 여행 기록. 일정에 담은 곳 가운데 리뷰를 쓴 곳이 모인다. 링크가 있으면 로그인하지 않아도 본다. 사진은 #36에서 더한다
export default function TripLog() {
  const { key } = useParams();
  const { me } = useAuth();
  const [log, setLog] = useState<Log>();
  const [error, setError] = useState<number>();
  const [copied, setCopied] = useState<{ text: string; error?: boolean }>();
  const path = `/api/logs/${encodeURIComponent(key!)}`;
  const known = me !== undefined;

  // 내 기록이면 나에게만 보이는 안내가 함께 온다. 로그아웃하면 다시 읽는다
  useEffect(() => {
    if (!known) return;
    let open = true;
    setLog(undefined);
    setError(undefined);
    api<Log>(path).then(
      (l) => open && setLog(l),
      (e) => open && setError(e instanceof ApiError ? e.status : 0),
    );
    return () => {
      open = false;
    };
  }, [path, known, me?.id]);

  // 이 화면의 주소가 곧 기록 링크다
  const copyLink = () =>
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(location.origin + location.pathname))
      .then(
        () => setCopied({ text: '링크를 복사했어요. 받은 사람은 누구나 볼 수 있어요.' }),
        () => setCopied({ text: '복사하지 못했어요. 주소창의 주소를 복사해 주세요.', error: true }),
      );

  if (error === 404 || error === 400) return <NotFound />;
  if (error !== undefined)
    return (
      <p role="alert" className="wrap bad" style={{ paddingTop: '48px' }}>
        불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.
      </p>
    );
  if (!log) return null;

  const { mine, reviews } = log;
  const places = new Set(reviews.map((r) => r.placeId)).size;
  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>{`${log.title} 기록 | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', gap: '16px 24px' }}>
        <div style={{ minWidth: '0', overflowWrap: 'anywhere' }}>
          <p className="sub">{log.nickname && `${log.nickname} 님의 `}여행 기록</p>
          <h1 className="h1" style={{ marginTop: '2px' }}>
            {log.title}
          </h1>
          {log.startDate && log.endDate && (
            <p className="sub" style={{ marginTop: '6px' }}>
              {period(log.startDate, log.endDate)}, {places}곳
            </p>
          )}
        </div>
        <div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
            {mine && (
              <Link to={`/trips/${mine.tripId}`} className="btn sec2">
                일정 보기
              </Link>
            )}
            <button type="button" className="btn sec2" onClick={copyLink}>
              링크 복사
            </button>
            {log.copyable && <CopyTrip path={path} />}
          </div>
          <p role="status" className={copied?.error ? 'bad' : 'cap'} style={{ marginTop: '8px' }}>
            {copied?.text}
          </p>
        </div>
      </div>
      {reviews.length > 0 ? (
        <div className="lgs">
          {reviews.map((r, i) => (
            <Entry key={i} review={r} />
          ))}
        </div>
      ) : (
        <div className="empty" style={{ marginTop: '32px' }}>
          <p className="h3">아직 모인 기록이 없어요</p>
          {mine && <p className="sub">이 여행에 담은 곳의 리뷰를 쓰면 여기에 자동으로 모여요.</p>}
        </div>
      )}
      {mine && mine.waiting.length > 0 && (
        <>
          <div className="und" style={{ marginTop: '48px', padding: '12px 20px' }}>
            <span>{waitingText(mine.waiting.map((w) => w.name))}</span>
            <Link
              className="txt"
              style={{ flex: 'none', fontSize: '15px' }}
              to={`/places/${mine.waiting[0].placeId}/review?trip=${mine.tripId}`}
              aria-label={`${mine.waiting[0].name} 리뷰 쓰기`}
            >
              리뷰 쓰기
            </Link>
          </div>
          <p className="cap" style={{ marginTop: '8px' }}>
            이 안내는 나에게만 보여요. 기록에는 리뷰를 쓴 곳만 나와요.
          </p>
        </>
      )}
    </section>
  );
}

const waitingText = (names: string[]) =>
  `${names.slice(0, 3).join(', ')}${names.length > 3 ? ` 외 ${names.length - 3}곳` : ''}의 리뷰가 아직 없어요`;

function Entry({ review: r }: { review: Log['reviews'][number] }) {
  const where = [area(r.address), r.works.join(', ')].filter(Boolean).join(' · ');
  const said = [r.status && ANSWERS[r.status], `만족도 ${r.rating}점`, ...r.tags.map((t) => TAGS[t]), r.edited && '수정됨'];
  return (
    <article className="lge" data-photo={r.photos.length > 0}>
      {r.photos.length > 0 && <Photo id={r.photos[0]} alt={`${r.name} 사진 1`} />}
      <div>
      <p className="lgd">
        <b>{+r.visitedOn.slice(8)}</b>
        <span>
          {+r.visitedOn.slice(0, 4)}년 {+r.visitedOn.slice(5, 7)}월
          <br />
          {weekday(r.visitedOn)}
        </span>
      </p>
      <h2>
        <Link className="lgm" to={`/places/${r.placeId}`}>
          {r.name}
        </Link>
      </h2>
      {where && <p className="sub">{where}</p>}
      {r.content && <p style={{ marginTop: '14px', fontSize: '18px', lineHeight: '1.7', whiteSpace: 'pre-line' }}>{r.content}</p>}
      <p style={{ marginTop: '14px', fontSize: '15px' }}>{said.filter(Boolean).join(' · ')}</p>
      {r.then && (
        <p className="lgt">
          <strong style={{ display: 'block', fontWeight: '600' }}>그때{r.then.year && `, ${r.then.year}년`}</strong>
          {r.then.text}
        </p>
      )}
      <Photos ids={r.photos} name={r.name} from={1} />
      </div>
    </article>
  );
}
