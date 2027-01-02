import { Link } from 'react-router';
import type { PlaceItem, WorkPlace } from '@/shared/api';
import { Logo } from '@/widgets/layout';
import { BORDER, LAND, LANE, PROVINCE, RIVER, ROAD } from '../model/koreaMap';
import { nearArea } from '../model/nearArea';
import { SPARK } from '../model/spark';
import styles from './FilmMap.module.css';

const PINS = [
  { region: '서울', x: 49, y: 46 },
  { region: '인천', x: 31.5, y: 62.5 },
  { region: '강원', x: 85, y: 69 },
];

// 그림 지도. 땅과 길은 실제 모양이고 동그라미의 자리는 대략이다. 동그라미를 누르면 그 지역의 지도로 간다
export default function FilmMap({ items, spot }: { items: PlaceItem[]; spot?: WorkPlace }) {
  return (
    <div className={styles.map}>
      <svg viewBox="0 0 750 330" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <defs>
          {/* 숲의 얼룩. 자리는 꾸민 것이다 */}
          <filter id="film-map-wood" x="0" y="0" width="100%" height="100%">
            <feTurbulence type="fractalNoise" baseFrequency="0.014 0.018" numOctaves="5" seed="11" />
            <feColorMatrix values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 26 0 0 -13.6" />
            <feComposite in="SourceGraphic" operator="in" />
          </filter>
          <clipPath id="film-map-land">
            <path d={LAND} />
          </clipPath>
        </defs>
        <path d={LAND} className={styles.land} />
        <g clipPath="url(#film-map-land)">
          <rect width="750" height="330" className={styles.wood} filter="url(#film-map-wood)" />
        </g>
        <path d={PROVINCE + LANE} className={styles.lane} />
        <path d={RIVER} className={styles.river} />
        <path d={ROAD} className={styles.road} />
        <path d={ROAD} className={styles.middle} />
        <path d={BORDER} className={styles.border} />
      </svg>
      <i className={styles.fade} aria-hidden="true" />
      {/* 빈 곳을 눌러도 지도가 열린다. 같은 링크가 제목 옆에 있어 글쇠로는 건너뛴다 */}
      <Link to="/map" className={styles.all} tabIndex={-1} aria-hidden="true" />
      <div className={styles.label} aria-hidden="true">
        <Logo />
        FILM MAP
      </div>
      {PINS.map(({ region, x, y }) => {
        const count = items.filter((p) => p.address?.startsWith(region)).length;
        return (
          count > 0 && (
            <Link
              key={region}
              to={`/map?region=${encodeURIComponent(region)}`}
              className={styles.pin}
              style={{ left: `${x}%`, top: `${y}%` }}
              aria-label={`${region} ${count}곳 지도에서 보기`}
            >
              <b>{count}</b>
              {region}
            </Link>
          )
        );
      })}
      <svg className={styles.star} width="18" height="18" viewBox="-2 -2 28 28" aria-hidden="true">
        <path d={SPARK} />
      </svg>
      {spot && (
        <Link to={`/places/${spot.id}`} className={styles.spot}>
          <span aria-hidden="true">{[...spot.name][0]}</span>
          <strong>{spot.name}</strong>
          {nearArea(spot.address)}
        </Link>
      )}
      <span className={styles.north} aria-hidden="true">
        N
        <svg width="30" height="30" viewBox="0 0 24 24">
          <path d={SPARK} />
        </svg>
      </span>
    </div>
  );
}
