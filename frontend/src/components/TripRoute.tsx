import { useEffect, useState } from 'react';
import type { SharedPlace, TripPlace } from '../api';
import { hasSpot } from '../route';
import type { Spot } from '../route';
import MapBox from './MapBox';
import type { OpenMap } from './MapBox';

type Stop = Spot & { name: string };

// 하루의 촬영지를 순서대로 직선으로 잇는다
export default function TripRoute({ places, days }: { places: (TripPlace | SharedPlace)[]; days: number[] }) {
  // 장소가 있는 첫날부터 보여준다. 날짜를 안 정한 것만 있으면 첫날이다
  const [day, setDay] = useState(() => places.find((p) => p.day !== null && hasSpot(p))?.day ?? 1);
  const today = places.filter((p) => p.day === day);
  const stops = today.filter(hasSpot);

  return (
    <aside className="stick">
      <div className="box" style={{ padding: '20px' }}>
        <h2 className="h3">가는 순서</h2>
        {days.length > 1 && (
          <div className="chips" style={{ marginTop: '10px' }}>
            {days.map((d) => (
              <button key={d} type="button" className="chip" aria-pressed={d === day} onClick={() => setDay(d)}>
                {d}일
              </button>
            ))}
          </div>
        )}
        {stops.length > 0 && (
          <MapBox className="rmap" center={stops[0]} zoom={13} small>
            {(open) => <Line open={open} stops={stops} />}
          </MapBox>
        )}
        <p className="cap" style={{ marginTop: '10px' }}>
          {stops.length > 1
            ? '실제 길이 아니라 직선으로 이었어요.'
            : stops.length === 1
              ? '이날은 한 곳만 있어요.'
              : today.length
                ? '이날은 지도에 보여줄 장소가 없어요.'
                : '이날은 아직 장소가 없어요.'}
        </p>
      </div>
    </aside>
  );
}

function Line({ open: { map, maps }, stops }: { open: OpenMap; stops: Stop[] }) {
  // 메모만 바뀌었을 때 지도가 다시 움직이지 않게, 그릴 것이 달라졌을 때만 다시 그린다
  const key = JSON.stringify(stops.map((s) => [s.name, s.latitude, s.longitude]));
  useEffect(() => {
    const at = stops.map((s) => new maps.LatLng(s.latitude, s.longitude));
    const line = new maps.Polyline({
      map,
      path: at,
      strokeColor: '#cf3425',
      strokeWeight: 2,
      strokeStyle: 'shortdash',
    });
    const markers = stops.map((s, i) => {
      const el = document.createElement('div');
      el.className = 'rp';
      el.role = 'img';
      el.setAttribute('aria-label', `${i + 1}번째, ${s.name}`);
      const no = document.createElement('b');
      no.textContent = String(i + 1);
      el.append(no, s.name);
      return new maps.Marker({ map, position: at[i], icon: { content: el }, title: s.name });
    });
    const lats = stops.map((s) => s.latitude);
    const lngs = stops.map((s) => s.longitude);
    map.fitBounds(
      new maps.LatLngBounds(
        new maps.LatLng(Math.min(...lats), Math.min(...lngs)),
        new maps.LatLng(Math.max(...lats), Math.max(...lngs)),
      ),
      { top: 40, right: 50, bottom: 50, left: 50, maxZoom: 15 },
    );
    return () => {
      line.setMap(null);
      markers.forEach((m) => m.setMap(null));
    };
  }, [map, maps, key]);
  return null;
}
