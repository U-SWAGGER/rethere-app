import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { api, ApiError } from '../api';
import ConfirmDialog from '../components/ConfirmDialog';
import GroupedPins from '../components/GroupedPins';
import MapBox from '../components/MapBox';
import { Photo } from '../components/Photos';
import type { Pin } from '../components/PinLayer';
import { weekday } from '../dates';
import { byMonth, worksOf } from '../myReviews';
import type { MyReview } from '../myReviews';
import { ANSWERS } from '../review';

// 내 기록의 다녀온 곳
export default function Been() {
  const navigate = useNavigate();
  const [list, setList] = useState<MyReview[]>();
  const [failed, setFailed] = useState(false);
  const [picked, setWorkId] = useState(0);
  const [asking, setAsking] = useState<MyReview>();
  const [said, setSaid] = useState('');
  const [notDeleted, setNotDeleted] = useState(false);

  const load = () => {
    setFailed(false);
    api<MyReview[]>('/api/me/reviews').then(setList, () => setFailed(true));
  };
  useEffect(load, []);

  const remove = async (id: number) => {
    setSaid('');
    setNotDeleted(false);
    try {
      await api(`/api/reviews/${id}`, 'DELETE');
    } catch (e) {
      // 다른 창에서 이미 지웠으면 404다
      if (!(e instanceof ApiError && e.status === 404)) return setNotDeleted(true);
    }
    setList((old) => old?.filter((r) => r.id !== id));
    setSaid('리뷰를 지웠어요.');
  };

  if (failed)
    return (
      <div role="alert" style={{ paddingTop: '32px' }}>
        <p className="bad">다녀온 곳을 불러오지 못했어요.</p>
        <button type="button" className="txt" onClick={load}>
          다시 불러오기
        </button>
      </div>
    );
  if (!list) return null;
  if (!list.length)
    return (
      <div className="empty" style={{ marginTop: '32px' }}>
        <p className="h3">아직 다녀온 곳이 없어요</p>
        <p className="sub">다녀온 장소에서 리뷰를 쓰면 날짜와 지금 모습이 여기에 남아요.</p>
        <Link to="/map" className="btn pri">
          촬영지 찾기
        </Link>
      </div>
    );

  const works = worksOf(list);
  // 고른 작품의 마지막 리뷰를 지우면 전체로 돌아간다
  const workId = works.some((w) => w.id === picked) ? picked : 0;
  const shown = workId ? list.filter((r) => r.works.some((w) => w.id === workId)) : list;
  // 처음 맞춘 지도를 그대로 쓰므로 모든 핀으로 자리를 잡고, 거르면 핀만 줄어든다
  const all = pinsOf(list);

  return (
    <div className={all.length ? 'split' : undefined} style={{ paddingTop: '32px' }}>
      <div>
        <p role="status" className="sub">
          {said}
        </p>
        {notDeleted && (
          <p role="alert" className="bad">
            지우지 못했어요. 잠시 뒤에 다시 눌러 주세요.
          </p>
        )}
        {works.length > 1 && (
          <div style={{ marginBottom: '24px', display: 'flex', justifyContent: 'flex-end' }}>
            <label className="cap" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              작품
              <select className="sel" value={workId} onChange={(e) => setWorkId(Number(e.target.value))}>
                <option value={0}>전체</option>
                {works.map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.title}
                  </option>
                ))}
              </select>
            </label>
          </div>
        )}
        {byMonth(shown).map((g) => (
          <section key={g.month} style={{ marginBottom: '36px' }}>
            <h2 className="h2" style={{ fontSize: '23px', marginBottom: '12px' }}>
              {g.month}
            </h2>
            {g.items.map((r) => (
              <Record key={r.id} review={r} onDelete={() => setAsking(r)} />
            ))}
          </section>
        ))}
        {asking && (
          <ConfirmDialog
            title="리뷰를 지울까요?"
            text="장소와 여행 기록에서 바로 사라지고 되살릴 수 없어요. 확인한 날짜와 지금 모습은 누구인지 알 수 없게 남아요."
            action="지우기"
            onConfirm={() => remove(asking.id)}
            onClose={() => setAsking(undefined)}
          />
        )}
      </div>
      {all.length > 0 && (
        <aside className="stick">
          <MapBox className="pl-map wk-map" center={all[0]} zoom={13} fit={all} small>
            {(open) => (
              <GroupedPins open={open} pins={pinsOf(shown)} onSelect={(id) => navigate(`/places/${id}`)} />
            )}
          </MapBox>
          <p className="cap" style={{ marginTop: '10px' }}>
            다녀온 곳을 지도에 모았어요.
          </p>
        </aside>
      )}
    </div>
  );
}

function Record({ review: r, onDelete }: { review: MyReview; onDelete: () => void }) {
  // 같은 곳을 여러 번 다녀올 수 있어서 날짜도 읽어 준다
  const label = `${r.place?.name ?? '볼 수 없는 장소'} ${r.visitedOn.replaceAll('-', '.')} 리뷰`;
  const works = r.noWork ? '작품은 안 봤어요' : r.works.map((w) => w.title).join(', ');
  return (
    <article className="rec">
      <div>
        <span className="dd">{+r.visitedOn.slice(8)}</span>
        <span className="cap" style={{ display: 'block', marginTop: '6px' }}>
          {weekday(r.visitedOn)}
        </span>
      </div>
      <div>
        {r.photos.length ? <Photo id={r.photos[0]} alt={`${label} 사진`} /> : <span className="ph noim">사진 없음</span>}
        {r.photos.length > 1 && <p className="cap">사진 {r.photos.length}장</p>}
      </div>
      <div style={{ minWidth: '0', overflowWrap: 'anywhere' }}>
        <h3>
          {r.place ? (
            <Link className="nm" to={`/places/${r.place.placeId}`}>
              {r.place.name}
            </Link>
          ) : (
            '볼 수 없는 장소'
          )}
        </h3>
        {works && (
          <p className="sub" style={{ fontSize: '15px' }}>
            {works}
          </p>
        )}
        <p style={{ marginTop: '6px', fontSize: '15px' }}>
          {r.status && (
            <>
              <strong style={{ fontWeight: '600' }}>
                {ANSWERS[r.status]}
                {r.statusNote && `: ${r.statusNote}`}
              </strong>
              ,{' '}
            </>
          )}
          만족도 {r.rating}점{r.edited && ', 수정됨'}
        </p>
        {r.content && <p style={{ marginTop: '6px', whiteSpace: 'pre-line' }}>{r.content}</p>}
      </div>
      <div className="ract">
        {r.place && (
          <Link className="txt" style={{ marginRight: '18px' }} to={`/reviews/${r.id}/edit`} aria-label={`${label} 고치기`}>
            고치기
          </Link>
        )}
        <button type="button" className="txt" onClick={onDelete} aria-label={`${label} 지우기`}>
          지우기
        </button>
      </div>
    </article>
  );
}

// 핀은 장소마다 하나다. 위치를 공개하지 않거나 숨긴 곳은 찍지 않는다
function pinsOf(list: MyReview[]): Pin[] {
  const pins = new Map<number, Pin>();
  for (const { place: p } of list)
    if (p && p.latitude !== null && p.longitude !== null)
      pins.set(p.placeId, { ...p, latitude: p.latitude, longitude: p.longitude });
  return [...pins.values()];
}
