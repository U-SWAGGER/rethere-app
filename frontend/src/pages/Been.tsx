import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { api } from '../api';
import GroupedPins from '../components/GroupedPins';
import MapBox from '../components/MapBox';
import type { Pin } from '../components/PinLayer';
import { weekday } from '../dates';
import { byMonth, worksOf } from '../myReviews';
import type { MyReview } from '../myReviews';
import { ANSWERS } from '../review';

// 내 기록의 다녀온 곳. 고치기와 지우기는 #35, 사진은 #36에서 더한다
export default function Been() {
  const navigate = useNavigate();
  const [list, setList] = useState<MyReview[]>();
  const [failed, setFailed] = useState(false);
  const [workId, setWorkId] = useState(0);

  const load = () => {
    setFailed(false);
    api<MyReview[]>('/api/me/reviews').then(setList, () => setFailed(true));
  };
  useEffect(load, []);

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
  const shown = workId ? list.filter((r) => r.works.some((w) => w.id === workId)) : list;
  // 처음 맞춘 지도를 그대로 쓰므로 모든 핀으로 자리를 잡고, 거르면 핀만 줄어든다
  const all = pinsOf(list);

  return (
    <div className={all.length ? 'split' : undefined} style={{ paddingTop: '32px' }}>
      <div>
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
              <Record key={r.id} review={r} />
            ))}
          </section>
        ))}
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

function Record({ review: r }: { review: MyReview }) {
  const works = r.noWork ? '작품은 안 봤어요' : r.works.map((w) => w.title).join(', ');
  return (
    <article className="rec">
      <div>
        <span className="dd">{+r.visitedOn.slice(8)}</span>
        <span className="cap" style={{ display: 'block', marginTop: '6px' }}>
          {weekday(r.visitedOn)}
        </span>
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
          만족도 {r.rating}점
        </p>
        {r.content && <p style={{ marginTop: '6px', whiteSpace: 'pre-line' }}>{r.content}</p>}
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
