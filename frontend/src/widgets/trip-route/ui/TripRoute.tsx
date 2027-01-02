import { useEffect, useState } from 'react';
import { hasSpot } from '@/entities/trip';
import { MapBox } from '@/features/show-map';
import type { OpenMap } from '@/features/show-map';
import type { SharedPlace, TripPlace } from '@/shared/api';
import type { Spot } from '@/shared/lib';
import { Chips } from '@/shared/ui';
import styles from './TripRoute.module.css';

type Stop = Spot & { name: string };

// 하루의 촬영지를 순서대로 직선으로 잇는다
export default function TripRoute({ places, days }: { places: (TripPlace | SharedPlace)[]; days: number[] }) {
  // 장소가 있는 첫날부터 보여준다. 날짜를 안 정한 것만 있으면 첫날이다
  const [picked, setDay] = useState(() => places.find((p) => p.day !== null && hasSpot(p))?.day ?? 1);
  // 보고 있는 동안 일행이 날짜를 줄이면 그날이 없어진다
  const day = days.includes(picked) ? picked : 1;
  const today = places.filter((p) => p.day === day);
  const stops = today.filter(hasSpot);

  return (
    <section className={styles.route} aria-labelledby="route-title">
      <h2 id="route-title">가는 순서</h2>
      {days.length > 1 && (
        <Chips
          label="지도에서 볼 날"
          options={days.map((d) => ({ value: String(d), label: `${d}일` }))}
          value={String(day)}
          onChange={(d) => setDay(Number(d))}
        />
      )}
      {stops.length > 0 && (
        <MapBox className={styles.map} center={stops[0]} zoom={13} small>
          {(open) => <Line open={open} stops={stops} />}
        </MapBox>
      )}
      <p>
        {stops.length > 1
          ? '실제 길이 아니라 직선으로 이었어요.'
          : stops.length === 1
            ? '이날은 한 곳만 있어요.'
            : today.length
              ? '이날은 지도에 보여줄 장소가 없어요.'
              : '이날은 아직 장소가 없어요.'}
      </p>
    </section>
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
      // 네이버 지도는 CSS 변수를 읽지 못한다
      strokeColor: getComputedStyle(document.documentElement).getPropertyValue('--color-ink').trim(),
      strokeWeight: 2,
      strokeStyle: 'shortdash',
    });
    const markers = stops.map((s, i) => {
      const el = document.createElement('div');
      el.className = styles.stop;
      el.role = 'img';
      el.setAttribute('aria-label', `${i + 1}번째, ${s.name}`);
      const no = document.createElement('b');
      no.textContent = String(i + 1);
      const name = document.createElement('span');
      name.textContent = s.name;
      el.append(no, name);
      return new maps.Marker({ map, position: at[i], icon: { content: el }, title: s.name });
    });
    const lats = stops.map((s) => s.latitude);
    const lngs = stops.map((s) => s.longitude);
    map.fitBounds(
      new maps.LatLngBounds(
        new maps.LatLng(Math.min(...lats), Math.min(...lngs)),
        new maps.LatLng(Math.max(...lats), Math.max(...lngs)),
      ),
      { top: 40, right: 60, bottom: 60, left: 60, maxZoom: 15 },
    );
    return () => {
      line.setMap(null);
      markers.forEach((m) => m.setMap(null));
    };
  }, [map, maps, key]);
  return null;
}
