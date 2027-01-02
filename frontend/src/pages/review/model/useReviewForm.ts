import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { missing, worksToShow } from '@/entities/review';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Answer, MyReview, PlaceDetail, Tag } from '@/shared/api';
import { koreaToday } from '@/shared/lib';

/** id가 있으면 올린 사진이고, blob이 있으면 아직 올리지 않은 사진이다 */
export type Picked = { url: string; id?: number; blob?: Blob };

const toggle = <T,>(list: T[], item: T) => (list.includes(item) ? list.filter((x) => x !== item) : [...list, item]);

/** 리뷰에 적은 것과 보내기. review가 있으면 고치는 것이다 */
export function useReviewForm(place: PlaceDetail, review?: MyReview) {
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

  const left = missing({ visitedOn, workIds, noWork, rating, status, statusNote });
  // iPhone의 달력은 max를 지키지 않아서 미래도 골라진다. 날짜 칸 아래에서 알리고 저장을 막는다
  const late = visitedOn > today;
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

  const save = async () => {
    if (saving) return;
    setTried(true);
    setError('');
    if (left.length || late) return;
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

  return {
    today,
    tripId,
    visitedOn,
    setVisitedOn,
    workIds,
    noWork,
    shown,
    pickWork: (id: number) => {
      setNoWork(false);
      setWorkIds(toggle(workIds, id));
    },
    pickNoWork: () => {
      setNoWork(!noWork);
      setWorkIds([]);
    },
    q,
    setQ,
    rating,
    setRating,
    status,
    setStatus,
    statusNote,
    setStatusNote,
    tags,
    pickTag: (tag: Tag) => setTags(toggle(tags, tag)),
    content,
    setContent,
    photos,
    addPhotos: (added: Picked[]) => setPhotos((old) => [...old, ...added]),
    removePhoto: (photo: Picked) => {
      setPhotos((old) => old.filter((p) => p !== photo));
      if (photo.id) setRemoved((old) => [...old, photo.id!]);
      else URL.revokeObjectURL(photo.url);
    },
    tried,
    late,
    /** 보내지 못한 까닭. 없으면 빈 글자다 */
    problem: error || (tried && left.length > 0 ? `아직 안 고른 것: ${left.join(', ')}` : ''),
    saving,
    save,
    done,
    /** 리뷰는 남았지만 올리지 못한 사진의 수 */
    waiting: photos.filter((p) => p.blob).length,
    resend,
  };
}
