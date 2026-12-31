import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api, ApiError } from '../api';
import type { PlaceDetail } from '../api';
import { checkedAgo } from '../checkedAgo';
import { closedDaysText } from '../closedDays';
import AddToTrip from '../components/AddToTrip';
import CheckMark from '../components/CheckMark';
import Crumb from '../components/Crumb';
import Evidence from '../components/Evidence';
import MapBox from '../components/MapBox';
import Nearby from '../components/Nearby';
import Parking from '../components/Parking';
import PinLayer from '../components/PinLayer';
import PlaceReviews from '../components/PlaceReviews';
import { useReport } from '../components/ReportDialog';
import SaveButton from '../components/SaveButton';
import { mapLinks, openApp, phoneOf } from '../mapLinks';
import { useSaved } from '../useSaved';
import { STATE_TONE, stateText } from '../visitState';
import NotFound from './NotFound';

// 장소 상세
export default function Place() {
  const { placeId } = useParams();
  // 다른 장소로 옮기면 앞의 내용을 비우고 새로 시작한다
  return <Detail key={placeId} placeId={placeId!} />;
}

function Detail({ placeId }: { placeId: string }) {
  const [place, setPlace] = useState<PlaceDetail>();
  const [failure, setFailure] = useState<'missing' | 'error'>();
  const saved = useSaved();
  const [requestFix, fixDialog] = useReport();

  const load = () => {
    setFailure(undefined);
    api<PlaceDetail>(`/api/places/${encodeURIComponent(placeId)}`)
      .then(setPlace)
      // 번호가 아닌 주소는 400이다. 없는 장소와 똑같이 다룬다
      .catch((e) => setFailure(e instanceof ApiError && [400, 404].includes(e.status) ? 'missing' : 'error'));
  };
  useEffect(load, []);

  if (failure === 'missing') return <NotFound />;
  if (!place) {
    return (
      <div className="wk wrap">
        <title>장소 | Re:There</title>
        <Crumb />
        {failure ? (
          <div className="empty" role="alert">
            <p className="h3">장소를 불러오지 못했어요</p>
            <p className="sub">잠시 뒤에 다시 시도해 주세요.</p>
            <button className="btn sec2" onClick={load}>
              다시 불러오기
            </button>
          </div>
        ) : (
          <p className="wk-n">불러오고 있어요.</p>
        )}
      </div>
    );
  }

  const { status, works, locationOpen, latitude, longitude } = place;
  const gone = place.visitState === 'GONE';
  const phone = phoneOf(navigator.userAgent);

  return (
    <div className="wk wrap">
      <title>{`${place.name} | Re:There`}</title>
      <Crumb here={place.name} />
      <div className="pl-top">
        <div>
          <p className="pl-kick">SCENE → PLACE</p>
          <div className="wk-nm">
            <h1>{place.name}</h1>
            {place.check && <CheckMark check={place.check} />}
          </div>
          {works.length > 0 && (
            <p className="pl-lead">
              {works[0].title}
              {works.length > 1 && ` 외 ${works.length - 1}편`} → 이곳의 오늘
            </p>
          )}
          <p className="pl-stat">
            <strong data-s={STATE_TONE[place.visitState]}>
              {stateText({ visitState: place.visitState, access: status.access })}
            </strong>
            {status.lastCheckedOn && <span title={status.lastCheckedOn}>{checkedAgo(status.lastCheckedOn)}</span>}
            {locationOpen && <Link to="#pl-src">근거 보기 ↓</Link>}
          </p>
        </div>
        <div className="pl-act">
          <SaveButton place={place} saved={saved} />
        </div>
      </div>

      <div className="pl-grid">
        <div className="pl-main">
          <figure className="pl-hero">
            <i />
            <i />
            <i />
            <i />
            <span className="pl-tag">PLACE / NOW</span>
            <div className="pl-photo">
              <span className="sub">{locationOpen ? '현장 사진 준비 중' : '사진 없음'}</span>
            </div>
          </figure>
          {!locationOpen && <p className="pl-cap">정확한 위치를 공개하지 않는 곳이에요.</p>}
          {(place.notice || gone) && <p className="pl-cap">{place.notice || '지금은 없어진 곳이에요.'}</p>}
          {place.aliases.length > 0 && <p className="pl-cap">다른 이름: {place.aliases.join(', ')}</p>}

          <section className="pl-sec">
            <h2>이곳에서 찍은 작품</h2>
            {works.map((w) => (
              <article key={w.id} className="wk-scn">
                {(w.type || w.year) && <small>{[w.type, w.year].filter(Boolean).join(' · ')}</small>}
                <h3>
                  <Link to={`/works/${w.id}`}>{w.title}</Link>
                </h3>
                {w.scenes.length > 0 && (
                  <details>
                    <summary style={{ cursor: 'pointer', width: 'fit-content', padding: '8px 0' }}>이 장면 보기</summary>
                    {w.scenes.map((s, i) => (
                      <p key={i}>{s}</p>
                    ))}
                  </details>
                )}
                {w.notice && <p>{w.notice}</p>}
              </article>
            ))}
          </section>
          {locationOpen && !gone && <PlaceReviews placeId={place.id} name={place.name} />}
          {locationOpen && <Nearby placeId={place.id} />}
        </div>

        <aside className="pl-side">
          <h2>이 장면을 여행으로</h2>
          <dl>
            <dt>주소</dt>
            <dd>
              {place.address ?? (locationOpen ? '확인 중' : '공개하지 않아요')}
              {place.addressOld && ' (옛 행정구역 이름)'}
            </dd>
            {place.type && (
              <>
                <dt>장소 유형</dt>
                <dd>{place.type}</dd>
              </>
            )}
            {locationOpen && !gone && (
              <>
                <dt>쉬는 날</dt>
                <dd>
                  {place.closedDays ? closedDaysText(place.closedDays) : '휴무일 정보 없음'}
                </dd>
              </>
            )}
          </dl>
          {place.visitState === 'OPEN' && <p className="pl-note">방문 가능은 영업 중이라는 뜻이 아니에요.</p>}
          <AddToTrip place={place} />
          {locationOpen && !gone && (
            <nav className="pl-nav" aria-labelledby="pl-nav">
              <h3 id="pl-nav">길찾기</h3>
              <div>
                {mapLinks(place, phone, window.location.origin).map((m) => (
                  <a
                    key={m.label}
                    href={m.href}
                    // 앱을 새 창에서 열면 빈 창이 남는다
                    target={m.fallback ? undefined : '_blank'}
                    rel="noopener noreferrer"
                    onClick={(e) => {
                      if (phone !== 'ios' || !m.fallback) return;
                      e.preventDefault();
                      openApp(m.href, m.fallback);
                    }}
                  >
                    {m.label}
                  </a>
                ))}
              </div>
            </nav>
          )}
          {/* 위치를 공개하지 않는 곳은 글로 위치가 드러날 수 있어서 서버가 받지 않는다 */}
          {locationOpen && (
            <button type="button" className="pl-fix" onClick={() => requestFix({ placeId: place.id })}>
              정보가 달라요 · 수정 요청
            </button>
          )}
          {latitude !== null && longitude !== null && (
            <MapBox className="pl-map" center={{ latitude, longitude }} zoom={15} small>
              {(open) => (
                <PinLayer
                  open={open}
                  pins={[
                    {
                      placeId: place.id,
                      name: place.name,
                      latitude,
                      longitude,
                      visitState: place.visitState,
                      access: status.access,
                    },
                  ]}
                  selected={place.id}
                />
              )}
            </MapBox>
          )}
          {locationOpen && !gone && <Parking placeId={place.id} name={place.name} />}
          {locationOpen && <Evidence place={place} />}
        </aside>
      </div>
      {fixDialog}
    </div>
  );
}
