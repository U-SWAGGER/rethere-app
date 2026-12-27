import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../api';
import type { MapPin } from '../api';
import { checkedAgo } from '../checkedAgo';
import MapBox from '../components/MapBox';
import type { OpenMap } from '../components/MapBox';
import PinLayer from '../components/PinLayer';
import { pinQuery } from '../pinQuery';
import { STATE_TONE, stateText } from '../visitState';

// 지도. 장소 목록, 거르기, 핀 묶기는 #15에서 붙인다
export default function MapView() {
  // 작품을 보다가 왔으면 /map?work=작품번호다. 그 작품을 핀의 맨 앞에 둔다
  const work = useSearchParams()[0].get('work');
  return (
    <div className="mapv">
      <title>지도 | Re:There</title>
      <h1 className="sr">촬영지 지도</h1>
      <MapBox
        // 전국이 다 보이는 곳
        center={{ latitude: 36.2, longitude: 127.9 }}
        zoom={7}
        without={
          <Link to="/works" className="btn sec2">
            작품에서 찾기
          </Link>
        }
      >
        {(open) => <Pins open={open} work={work} />}
      </MapBox>
    </div>
  );
}

function Pins({ open, work }: { open: OpenMap; work: string | null }) {
  const [pins, setPins] = useState<MapPin[]>([]);
  const [failed, setFailed] = useState(false);
  // 고른 장소는 지도를 옮겨 핀이 화면 밖으로 나가도 카드에 남긴다
  const [selected, setSelected] = useState<MapPin>();
  const latest = useRef(0);

  const load = () => {
    const turn = ++latest.current;
    api<{ items: MapPin[] }>(`/api/map/pins?${pinQuery(open.map.getBounds(), work)}`)
      .then(({ items }) => {
        // 지도를 빨리 움직이면 앞의 답이 늦게 올 수 있다
        if (turn !== latest.current) return;
        setPins(items);
        setFailed(false);
      })
      .catch(() => turn === latest.current && setFailed(true));
  };
  useEffect(() => {
    load();
    const moved = open.maps.Event.addListener(open.map, 'idle', load);
    return () => {
      latest.current++;
      open.maps.Event.removeListener(moved);
    };
  }, []);

  const pick = useRef((_: number) => {});
  pick.current = (id) => setSelected(pins.find((p) => p.placeId === id));

  return (
    <>
      <PinLayer open={open} pins={pins} selected={selected?.placeId} onSelect={(id) => pick.current(id)} />
      {failed && (
        <div className="mp-say" role="alert">
          촬영지를 불러오지 못했어요.
          <button className="txt" onClick={load}>
            다시 불러오기
          </button>
        </div>
      )}
      {selected && (
        <section className="msel" aria-label="고른 장소">
          <div className="msel-t">
            <h2 className="h3">{selected.name}</h2>
            <button className="ib" onClick={() => setSelected(undefined)} aria-label="닫기">
              ×
            </button>
          </div>
          {selected.address && <p className="sub">{selected.address}</p>}
          <p className="pl-stat">
            <strong data-s={STATE_TONE[selected.visitState]}>{stateText(selected)}</strong>
            {selected.lastCheckedOn && (
              <span title={selected.lastCheckedOn}>{checkedAgo(selected.lastCheckedOn)}</span>
            )}
          </p>
          <ul className="msel-w" aria-label="이곳에서 찍은 작품">
            {selected.works.map((w) => (
              <li key={w.id}>
                <Link to={`/works/${w.id}`}>{w.title}</Link>
              </li>
            ))}
          </ul>
          <Link to={`/places/${selected.placeId}`} className="btn pri">
            장소 보기
          </Link>
        </section>
      )}
    </>
  );
}
