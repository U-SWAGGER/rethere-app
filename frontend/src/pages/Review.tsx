import { useEffect, useState } from 'react';
import type { FormEvent, ReactNode } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';
import { api, ApiError } from '../api';
import type { PlaceDetail } from '../api';
import { useAuth, useMember } from '../auth';
import PhotoPicker from '../components/PhotoPicker';
import type { Picked } from '../components/PhotoPicker';
import PlaceStat from '../components/PlaceStat';
import { dayOf, koreaToday } from '../dates';
import type { MyReview } from '../myReviews';
import { ANSWERS, checkedNote, missing, TAGS, WORKS_SHOWN, worksToShow } from '../review';
import type { Answer, Tag } from '../review';
import NotFound from './NotFound';

const CONTENT_MAX = 500;

// 리뷰 쓰기
export default function Review() {
  const { placeId } = useParams();
  return <Page placeId={placeId!} />;
}

// 내 리뷰 고치기. 지웠거나 내 것이 아니거나 장소를 숨겼으면 없는 화면이다
export function ReviewEdit() {
  const { reviewId } = useParams();
  const me = useMember();
  const [list, setList] = useState<MyReview[]>();
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    if (me) api<MyReview[]>('/api/me/reviews').then(setList, () => setFailed(true));
  }, [me?.id]);

  if (!me) return null;
  if (failed) return <LoadError />;
  if (!list) return null;
  const review = list.find((r) => String(r.id) === reviewId);
  return review?.place ? <Page placeId={String(review.place.placeId)} review={review} /> : <NotFound />;
}

const LoadError = () => (
  <p role="alert" className="wrap bad" style={{ paddingTop: '48px' }}>
    불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.
  </p>
);

function Page({ placeId, review }: { placeId: string; review?: MyReview }) {
  const me = useMember();
  const name = review ? '리뷰 고치기' : '리뷰 쓰기';
  const [place, setPlace] = useState<PlaceDetail>();
  const [failure, setFailure] = useState<'missing' | 'error'>();

  useEffect(() => {
    api<PlaceDetail>(`/api/places/${encodeURIComponent(placeId)}`)
      .then(setPlace)
      .catch((e) => setFailure(e instanceof ApiError && [400, 404].includes(e.status) ? 'missing' : 'error'));
  }, [placeId]);

  if (!me) return null;
  if (failure === 'missing') return <NotFound />;
  if (failure) return <LoadError />;
  if (!place) return null;
  return (
    <>
      <title>{`${place.name} ${name} | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <nav className="crumb wrap" aria-label="지금 위치">
        <Link to={`/places/${place.id}`}>{place.name}</Link>
        <span aria-hidden="true">&gt;</span>
        <span>{name}</span>
      </nav>
      <section className="wrap">
        {place.locationOpen ? (
          <Form place={place} review={review} />
        ) : (
          <p className="sub">정확한 위치를 공개하지 않는 곳이라 리뷰를 {review ? '고칠 수 없어요' : '받지 않아요'}.</p>
        )}
      </section>
    </>
  );
}

function Form({ place, review }: { place: PlaceDetail; review?: MyReview }) {
  const navigate = useNavigate();
  const { openLogin } = useAuth();
  const today = koreaToday();
  // 여행 기록에서 왔으면 그 여행의 리뷰로 남긴다. 여행 기간이 아닌 날에 다녀왔어도 기록에 들어간다
  const tripId = Number(useSearchParams()[0].get('trip')) || null;
  const [visitedOn, setVisitedOn] = useState(review?.visitedOn ?? '');
  // 작품이 하나뿐이면 골라 둔다
  const [workIds, setWorkIds] = useState(
    review ? review.works.map((w) => w.id) : place.works.length === 1 ? [place.works[0].id] : [],
  );
  const [noWork, setNoWork] = useState(review?.noWork ?? false);
  const [q, setQ] = useState('');
  const [rating, setRating] = useState(review?.rating ?? 0);
  const [status, setStatus] = useState<Answer | ''>(review?.status ?? '');
  const [statusNote, setStatusNote] = useState(review?.statusNote ?? '');
  const [tags, setTags] = useState<Tag[]>(review?.tags ?? []);
  const [content, setContent] = useState(review?.content ?? '');
  const [tried, setTried] = useState(false);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [done, setDone] = useState(false);
  const [photos, setPhotos] = useState<Picked[]>(
    review?.photos.map((id) => ({ id, url: `/api/photos/${id}` })) ?? [],
  );
  const [removed, setRemoved] = useState<number[]>([]);
  const [createdId, setCreatedId] = useState<number>();

  const left = missing({ visitedOn, workIds, noWork, rating, status, statusNote }, today);
  const shown = worksToShow(place.works, workIds, q);

  // 글을 저장한 뒤에 부른다. 된 것은 빼 두므로 다시 부르면 남은 것만 보낸다. 모두 됐으면 참이다
  const sendPhotos = async (reviewId: number) => {
    let ok = true;
    const failed = (e: unknown) => {
      ok = false;
      if (e instanceof ApiError && e.status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
    };
    for (const id of removed) {
      try {
        await api(`/api/photos/${id}`, 'DELETE').catch((e) => {
          // 다른 창에서 이미 지웠으면 404다
          if (!(e instanceof ApiError && e.status === 404)) throw e;
        });
        setRemoved((old) => old.filter((x) => x !== id));
      } catch (e) {
        failed(e);
      }
    }
    for (const { url, blob } of photos) {
      if (!blob) continue;
      try {
        const { id } = await api<{ id: number }>(`/api/reviews/${reviewId}/photos`, 'POST', blob);
        setPhotos((old) => old.map((p) => (p.url === url ? { url, id } : p)));
      } catch (e) {
        failed(e);
      }
    }
    return ok;
  };

  const resend = async () => {
    if (saving || !createdId) return;
    setSaving(true);
    await sendPhotos(createdId);
    setSaving(false);
  };

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (saving) return;
    setTried(true);
    setError('');
    if (left.length) return;
    setSaving(true);
    try {
      const body = {
        visitedOn,
        workIds,
        noWork,
        rating,
        status,
        statusNote: status === 'OTHER' ? statusNote : null,
        tags,
        // 서버는 줄바꿈이 아닌 제어 문자를 받지 않는다. 붙여 넣은 글에는 탭이 흔하다
        content: content.replace(/\t/g, ' '),
      };
      if (review) {
        await api(`/api/reviews/${review.id}`, 'PATCH', body);
        if (await sendPhotos(review.id)) navigate('/records', { replace: true });
        else setError('글은 고쳤지만 사진은 다 바꾸지 못했어요. 다시 눌러 주세요.');
      } else {
        const { id } = await api<{ id: number }>('/api/reviews', 'POST', { placeId: place.id, tripId, ...body });
        // 사진이 실패해도 글은 남았다. 여기서부터는 글을 다시 보내지 않는다
        setCreatedId(id);
        await sendPhotos(id);
        setDone(true);
      }
    } catch (e) {
      const code = e instanceof ApiError ? e.status : 0;
      if (code === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (code === 400) setError('쓸 수 없는 글자나 날짜가 있어요. 다시 확인해 주세요.');
      else if (code === 404 || code === 409) setError(review ? '지금은 고칠 수 없는 리뷰예요.' : '지금은 리뷰를 남길 수 없는 장소예요.');
      else setError(`${review ? '고치지' : '남기지'} 못했어요. 잠시 뒤에 다시 눌러 주세요.`);
    } finally {
      setSaving(false);
    }
  };

  const waiting = photos.filter((p) => p.blob).length;
  if (done)
    return (
      <div className="empty" role="status">
        <p className="h3">기록을 남겼어요</p>
        <p className="sub">{place.name}의 지금 모습을 알려 주셔서 고마워요.</p>
        {waiting > 0 && (
          <div role="alert">
            <p className="bad">사진 {waiting}장을 올리지 못했어요. 글은 잘 남았어요.</p>
            <button type="button" className="btn sec2" aria-disabled={saving} onClick={resend}>
              사진 다시 올리기
            </button>
          </div>
        )}
        <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'center', gap: '8px' }}>
          <Link className="btn pri" to={tripId ? `/trips/${tripId}` : '/records'} replace>
            {tripId ? '여행으로 돌아가기' : '내 기록 보기'}
          </Link>
          <Link className="btn sec2" to={`/places/${place.id}`} replace>
            장소로 돌아가기
          </Link>
        </div>
      </div>
    );

  return (
    <div className="split">
      <form className="form" onSubmit={save} noValidate>
        <h1 className="h1">
          {place.name},<br />
          어땠나요?
        </h1>
        <p className="sub" style={{ margin: '10px 0 28px' }}>
          날짜, 작품, 만족도, 지금 모습만 고르면 남길 수 있어요.
        </p>
        <fieldset>
          <legend>언제 다녀왔나요?</legend>
          <div className="chips">
            {[
              ['오늘', today],
              ['어제', dayOf(today, 0)],
            ].map(([label, date]) => (
              <Chip key={label} on={visitedOn === date} onPick={() => setVisitedOn(date)}>
                {label}
              </Chip>
            ))}
            <input
              type="date"
              className="fld"
              style={{ width: '172px' }}
              aria-label="다녀온 날짜"
              max={today}
              value={visitedOn}
              onChange={(e) => setVisitedOn(e.target.value)}
            />
          </div>
        </fieldset>
        <fieldset>
          <legend>어떤 작품을 보고 갔나요?</legend>
          <div>
            {place.works.length > WORKS_SHOWN && (
              <input
                type="text"
                className="fld"
                style={{ marginBottom: '12px' }}
                aria-label="작품 찾기"
                placeholder={`작품 ${place.works.length}편에서 찾기`}
                maxLength={50}
                autoComplete="off"
                value={q}
                onChange={(e) => setQ(e.target.value)}
                // 찾다가 Enter를 눌러도 리뷰를 보내지 않는다
                onKeyDown={(e) => e.key === 'Enter' && e.preventDefault()}
              />
            )}
            <div className="chips">
              {shown.map((w) => (
                <Chip
                  key={w.id}
                  on={workIds.includes(w.id)}
                  onPick={() => {
                    setNoWork(false);
                    setWorkIds(toggle(workIds, w.id));
                  }}
                >
                  {w.title}
                </Chip>
              ))}
              <Chip
                on={noWork}
                onPick={() => {
                  setNoWork(!noWork);
                  setWorkIds([]);
                }}
              >
                작품은 안 봤어요
              </Chip>
            </div>
            <p className="sub" role="status">
              {q.trim() && shown.every((w) => workIds.includes(w.id)) && '더 찾은 작품이 없어요.'}
            </p>
          </div>
        </fieldset>
        <fieldset>
          <legend>얼마나 만족했나요?</legend>
          <div style={{ marginLeft: '-8px', display: 'flex', alignItems: 'center' }}>
            {[1, 2, 3, 4, 5].map((n) => (
              <button
                key={n}
                type="button"
                className="star"
                aria-pressed={rating === n}
                aria-label={`5점 중 ${n}점`}
                onClick={() => setRating(n)}
              >
                <svg
                  width="34"
                  height="34"
                  viewBox="0 0 24 24"
                  aria-hidden="true"
                  style={{ color: n <= rating ? '#cf3425' : '#fff' }}
                >
                  <path
                    d="M12 3.200 14.700 8.900 20.900 9.700 16.400 14 17.500 20.200 12 17.200 6.500 20.200 7.600 14 3.100 9.700 9.300 8.900Z"
                    fill="currentColor"
                    stroke="#cf3425"
                    strokeWidth="1.400"
                    strokeLinejoin="round"
                  />
                </svg>
              </button>
            ))}
            <strong style={{ marginLeft: '10px', fontSize: '18px' }}>{rating > 0 && `${rating}점`}</strong>
          </div>
        </fieldset>
        <fieldset>
          <legend>지금은 어떤 모습인가요?</legend>
          <div className="chips">
            {(Object.keys(ANSWERS) as Answer[]).map((a) => (
              <Chip key={a} on={status === a} onPick={() => setStatus(a)}>
                {ANSWERS[a]}
              </Chip>
            ))}
          </div>
          {status === 'OTHER' && (
            <div style={{ marginTop: '14px' }}>
              <label className="lab" htmlFor="note">
                어떤 모습이었나요?
              </label>
              <input
                id="note"
                className="fld"
                maxLength={50}
                autoComplete="off"
                aria-invalid={tried && !statusNote.trim()}
                placeholder="예: 공사 중이라 가까이 갈 수 없었어요"
                value={statusNote}
                onChange={(e) => setStatusNote(e.target.value)}
              />
            </div>
          )}
          <p className="sub" aria-live="polite" style={{ marginTop: '10px', fontSize: '15px' }}>
            {status === 'SAME' && review
              ? '고친 날짜로 마지막 확인일을 다시 정해요.'
              : status && checkedNote(status, visitedOn, place.status.lastCheckedOn, today)}
          </p>
        </fieldset>
        <fieldset>
          <legend>
            더 남기고 싶은 이야기{' '}
            <span className="cap" style={{ fontWeight: '500' }}>
              비워 두어도 돼요
            </span>
          </legend>
          <div className="chips">
            {(Object.keys(TAGS) as Tag[]).map((t) => (
              <Chip key={t} on={tags.includes(t)} onPick={() => setTags(toggle(tags, t))}>
                {TAGS[t]}
              </Chip>
            ))}
          </div>
          <textarea
            className="fld"
            aria-label="글로 남기기"
            maxLength={CONTENT_MAX}
            style={{ height: '112px', marginTop: '12px', padding: '12px 14px', resize: 'vertical', display: 'block' }}
            placeholder="다음에 갈 사람에게 알려 주고 싶은 것"
            value={content}
            onChange={(e) => setContent(e.target.value)}
          />
          <p className="cap" style={{ marginTop: '4px', textAlign: 'right' }}>
            {content.length} / {CONTENT_MAX}
          </p>
          <PhotoPicker
            photos={photos}
            disabled={saving}
            onAdd={(added) => setPhotos((old) => [...old, ...added])}
            onRemove={(photo) => {
              setPhotos((old) => old.filter((p) => p !== photo));
              if (photo.id) setRemoved((old) => [...old, photo.id!]);
              else URL.revokeObjectURL(photo.url);
            }}
          />
        </fieldset>
        <div>
          {(error || (tried && left.length > 0)) && (
            <p role="alert" className="bad" style={{ marginBottom: '12px' }}>
              {error || `아직 안 고른 것: ${left.join(', ')}`}
            </p>
          )}
          <div style={{ display: 'flex', gap: '8px' }}>
            <button className="btn pri" type="submit" style={{ flex: '1' }} aria-disabled={saving}>
              {saving ? '저장하는 중' : review ? '고친 내용 저장' : '기록 남기기'}
            </button>
            <Link className="btn sec2" to={review ? '/records' : `/places/${place.id}`}>
              그만두기
            </Link>
          </div>
          <p className="cap" style={{ marginTop: '12px' }}>
            리뷰는 모두에게 공개돼요. 실제로 방문하지 않고 작성한 리뷰는 운영정책 위반으로 삭제될 수 있습니다.
          </p>
        </div>
      </form>
      <aside className="stick rvs">
        <div className="box" style={{ padding: '16px' }}>
          <h2 className="h3">{place.name}</h2>
          {place.address && (
            <p className="sub" style={{ fontSize: '15px' }}>
              {place.address}
            </p>
          )}
          <PlaceStat
            place={{
              visitState: place.visitState,
              access: place.status.access,
              lastCheckedOn: place.status.lastCheckedOn,
            }}
          />
        </div>
      </aside>
    </div>
  );
}

const toggle = <T,>(list: T[], item: T) => (list.includes(item) ? list.filter((x) => x !== item) : [...list, item]);

function Chip({ on, onPick, children }: { on: boolean; onPick: () => void; children: ReactNode }) {
  return (
    <button type="button" className="chip" aria-pressed={on} onClick={onPick}>
      {children}
    </button>
  );
}
