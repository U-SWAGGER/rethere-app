import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../api';
import type { MapPin, PlaceItem, PlaceList } from '../api';
import { area } from '../area';
import { askHere } from '../askHere';
import FilterInput from '../components/FilterInput';
import GroupedPins from '../components/GroupedPins';
import MapBox from '../components/MapBox';
import PlaceStat from '../components/PlaceStat';
import type { OpenMap } from '../components/MapBox';
import { distanceText, nearMe } from '@/shared/lib';
import type { Spot } from '@/shared/lib';
import { fitSpots } from '../fitSpots';
import { apiQuery, pageQuery, readPlaceFilter, STATES } from '../placeFilter';
import type { PlaceFilter } from '../placeFilter';

// 전국이 다 보이는 곳
const KOREA = { latitude: 36.2, longitude: 127.9 };
const KOREA_ZOOM = 7;

const hasPin = (p: PlaceItem): p is MapPin => p.latitude !== null && p.longitude !== null;

// 지도와 장소 목록. 목록과 핀은 같은 답을 쓴다. 조건은 주소에만 둔다
export default function MapView() {
  const [params, setParams] = useSearchParams();
  const filter = readPlaceFilter(params);
  const query = apiQuery(filter);
  const [found, setFound] = useState<{ query: string; list: PlaceList }>();
  const [failed, setFailed] = useState(false);
  const [tries, setTries] = useState(0);
  const [selected, setSelected] = useState<number>();
  // 모바일에서만 쓴다. PC에서는 둘 다 보인다
  const [view, setView] = useState<'list' | 'map'>('list');
  // 지도를 열었을 때만 있다. 없으면 목록에서 누른 장소로 바로 간다
  const [open, setOpen] = useState<OpenMap>();
  // 내 주변을 볼 때만 있다. 이 화면을 나가면 사라진다. 주소나 저장소에 적지 않는다
  const [here, setHere] = useState<Spot>();
  const [asking, setAsking] = useState(false);
  const [askFailed, setAskFailed] = useState('');

  useEffect(() => {
    let old = false;
    setFailed(false);
    api<PlaceList>(`/api/places?${query}`)
      // 조건을 빨리 바꾸면 앞의 답이 늦게 올 수 있다
      .then((list) => !old && setFound({ query, list }))
      .catch(() => !old && setFailed(true));
    return () => {
      old = true;
    };
  }, [query, tries]);

  const change = (part: Partial<PlaceFilter>, replace = false) => {
    setSelected(undefined);
    setParams(pageQuery({ ...filter, ...part }), { replace, preventScrollReset: true });
  };

  const list = found?.list;
  const items: (PlaceItem & { meters?: number })[] = !list ? [] : here ? nearMe(list.items, here) : list.items;
  const pins = items.filter(hasPin);
  const chosen = pins.find((p) => p.placeId === selected);

  const toggleNear = () => {
    setSelected(undefined);
    setAskFailed('');
    if (here) return setHere(undefined);
    setAsking(true);
    askHere()
      .then(setHere, (e: Error) => setAskFailed(e.message))
      .finally(() => setAsking(false));
  };

  // 조건이 바뀌면 거른 곳이 다 보이게 옮긴다
  useEffect(() => {
    if (!open || !found) return;
    if (here) fitSpots(open, [here, ...pins], 15);
    else if (found.query && pins.length > 0) fitSpots(open, pins, 14);
    else open.map.morph(new open.maps.LatLng(KOREA.latitude, KOREA.longitude), KOREA_ZOOM);
  }, [open, found?.query, here]);

  const show = (p: MapPin) => {
    setSelected(p.placeId);
    setView('map');
    open!.map.morph(new open!.maps.LatLng(p.latitude, p.longitude), Math.max(open!.map.getZoom(), 14));
  };

  return (
    <div className="mapg" data-v={view}>
      <title>지도 | Re:There</title>
      <h1 className="sr">촬영지 지도</h1>
      <div className="mlist">
        <div className="mtool">
          <div>
            <FilterInput
              className="fld"
              label="지도에서 거르기"
              placeholder="장소, 작품, 지역"
              value={filter.q}
              onChange={(q) => change({ q }, true)}
            />
            <select
              className="sel"
              aria-label="지역"
              value={filter.region}
              onChange={(e) => change({ region: e.target.value })}
            >
              <option value="">전국</option>
              {/* 주소에 적힌 지역이 목록에 없어도 고른 것으로 보이게 한다 */}
              {[...new Set([...(list?.regions ?? []), ...(filter.region ? [filter.region] : [])])].map((r) => (
                <option key={r}>{r}</option>
              ))}
            </select>
          </div>
          <div className="chips mst" role="group" aria-label="상태로 거르기">
            {STATES.map((s) => (
              <button
                key={s.value}
                className="chip"
                onClick={() => change({ state: s.value })}
                aria-pressed={filter.state === s.value}
              >
                {s.label}
                {/* 서버가 센 수는 1km로 거르기 전의 것이다 */}
                {list && !here && <span>{s.value ? list.counts[s.value] : sum(list)}</span>}
              </button>
            ))}
          </div>
          <button className="chip mnear" onClick={toggleNear} disabled={asking} aria-pressed={!!here}>
            {asking ? '지금 있는 곳을 찾고 있어요' : '내 주변 1km'}
            {here && <span aria-hidden="true">×</span>}
          </button>
          {here && <p className="sub mnear-t">지금 있는 곳에서 직선거리로 쟀어요. 내 위치는 저장하지 않아요.</p>}
          {askFailed && (
            <p className="mnear-t" role="alert">
              {askFailed}
            </p>
          )}
          {filter.work && (
            <button className="chip mwork" onClick={() => change({ work: '' })}>
              {list?.work?.title ?? '고른 작품'}만 보는 중 <span aria-hidden="true">×</span>
              <span className="sr">, 눌러서 모두 보기</span>
            </button>
          )}
        </div>
        <div className="mvt" role="group" aria-label="보는 방법">
          <button className="chip" onClick={() => setView('list')} aria-pressed={view === 'list'}>
            목록
          </button>
          <button className="chip" onClick={() => setView('map')} aria-pressed={view === 'map'}>
            지도
          </button>
        </div>
        <p className="sr" role="status">
          {list && `${here ? '내 주변 1km 안의 ' : ''}장소 ${items.length}곳`}
        </p>
        <div className="mrows">
          {failed ? (
            <div className="mnone" role="alert">
              <p className="h3">촬영지를 불러오지 못했어요</p>
              <button className="btn sec2" onClick={() => setTries(tries + 1)}>
                다시 불러오기
              </button>
            </div>
          ) : !list ? (
            <p className="mnone">불러오고 있어요.</p>
          ) : here && items.length === 0 ? (
            <div className="mnone">
              <p className="h3">{query ? '조건에 맞는 곳이 1km 안에 없어요' : '1km 안에 촬영지가 없어요'}</p>
              <button className="btn sec2" onClick={toggleNear}>
                내 주변 끄기
              </button>
            </div>
          ) : items.length === 0 ? (
            <div className="mnone">
              <p className="h3">조건에 맞는 곳이 없어요</p>
              <button className="btn sec2" onClick={() => change({ q: '', region: '', state: '', work: '' })}>
                조건 지우기
              </button>
            </div>
          ) : (
            items.map((p) =>
              open && hasPin(p) ? (
                <button key={p.placeId} className="mrow" onClick={() => show(p)} aria-pressed={p.placeId === selected}>
                  <Row place={p} />
                </button>
              ) : (
                <Link key={p.placeId} className="mrow" to={`/places/${p.placeId}`}>
                  <Row place={p} />
                </Link>
              ),
            )
          )}
        </div>
      </div>
      <div className="mm">
        <MapBox center={KOREA} zoom={KOREA_ZOOM}>
          {(opened) => (
            <>
              <Ready open={opened} onChange={setOpen} />
              <GroupedPins open={opened} pins={pins} selected={chosen?.placeId} onSelect={setSelected} />
              {here && <Me open={opened} here={here} />}
              {chosen && <Card place={chosen} onClose={() => setSelected(undefined)} />}
            </>
          )}
        </MapBox>
      </div>
    </div>
  );
}

const sum = ({ counts }: PlaceList) => counts.OPEN + counts.WAITING + counts.CLOSED;

// 지도가 열리고 닫힌 것을 목록에 알린다
function Ready({ open, onChange }: { open: OpenMap; onChange: (open?: OpenMap) => void }) {
  useEffect(() => {
    onChange(open);
    return () => onChange(undefined);
  }, [open]);
  return null;
}

// 지금 있는 곳의 표시. 누를 수 없다
function Me({ open: { map, maps }, here }: { open: OpenMap; here: Spot }) {
  useEffect(() => {
    const el = document.createElement('div');
    el.className = 'pin pin-me';
    el.role = 'img';
    el.setAttribute('aria-label', '지금 있는 곳');
    const marker = new maps.Marker({
      map,
      position: new maps.LatLng(here.latitude, here.longitude),
      icon: { content: el },
      title: '지금 있는 곳',
      clickable: false,
    });
    // 촬영지 핀을 가리지 않는다
    marker.setZIndex(0);
    return () => marker.setMap(null);
  }, [here]);
  return null;
}

function Row({ place: p }: { place: PlaceItem & { meters?: number } }) {
  return (
    <>
      <strong>{p.name}</strong>
      <span className="sub">
        {p.works[0].title}
        {p.workCount > 1 && ` 외 ${p.workCount - 1}편`}
        {p.address && ` · ${area(p.address)}`}
        {p.meters !== undefined && ` · ${distanceText(p.meters)}`}
      </span>
      <PlaceStat place={p} />
    </>
  );
}

function Card({ place: p, onClose }: { place: MapPin; onClose: () => void }) {
  return (
    <section className="msel" aria-label="고른 장소">
      <div className="msel-t">
        <h2 className="h3">{p.name}</h2>
        <button className="ib" onClick={onClose} aria-label="닫기">
          ×
        </button>
      </div>
      {p.address && <p className="sub">{p.address}</p>}
      <PlaceStat place={p} />
      <ul className="msel-w" aria-label="이곳에서 찍은 작품">
        {p.works.map((w) => (
          <li key={w.id}>
            <Link to={`/works/${w.id}`}>{w.title}</Link>
          </li>
        ))}
      </ul>
      <Link to={`/places/${p.placeId}`} className="btn pri">
        장소 보기
      </Link>
    </section>
  );
}
