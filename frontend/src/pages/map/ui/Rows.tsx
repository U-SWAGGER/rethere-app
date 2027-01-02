import { Link } from 'react-router';
import { area, PlaceStat } from '@/entities/place';
import { distanceText } from '@/shared/lib';
import { Button, Notice } from '@/shared/ui';
import { hasPin } from '../model/mapList';
import type { Row } from '../model/mapList';
import type { useMapView } from '../model/useMapView';
import styles from './Rows.module.css';

// 장소 목록. 지도를 열었으면 누른 곳을 지도에서 보여주고, 아니면 장소 화면으로 간다
export default function Rows({ v }: { v: ReturnType<typeof useMapView> }) {
  return <div className={styles.rows}>{content(v)}</div>;
}

function content(v: ReturnType<typeof useMapView>) {
  const { list, items, here } = v;
  if (v.failed)
    return (
      <Notice alert title="촬영지를 불러오지 못했어요" action={<Button onClick={v.retry}>다시 불러오기</Button>}>
        잠시 뒤에 다시 시도해 주세요.
      </Notice>
    );
  if (!list) return <p className={styles.wait}>불러오고 있어요.</p>;
  if (here && items.length === 0)
    return (
      <Notice
        title={v.picked ? '조건에 맞는 곳이 1km 안에 없어요' : '1km 안에 촬영지가 없어요'}
        action={<Button onClick={v.toggleNear}>내 주변 끄기</Button>}
      >
        내 주변을 끄면 다른 곳도 볼 수 있어요.
      </Notice>
    );
  if (items.length === 0)
    return (
      <Notice title="조건에 맞는 곳이 없어요" action={<Button onClick={v.clear}>조건 지우기</Button>}>
        말을 짧게 적거나 조건을 줄여 보세요.
      </Notice>
    );
  return (
    <ul>
      {items.map((p) => (
        <li key={p.placeId}>
          {v.open && hasPin(p) ? (
            <button type="button" className={styles.row} onClick={() => v.show(p)} aria-pressed={p.placeId === v.chosen?.placeId}>
              <Content place={p} />
            </button>
          ) : (
            <Link className={styles.row} to={`/places/${p.placeId}`}>
              <Content place={p} />
            </Link>
          )}
        </li>
      ))}
    </ul>
  );
}

function Content({ place: p }: { place: Row }) {
  return (
    <>
      <strong>{p.name}</strong>
      <span className={styles.works}>
        {p.works[0].title}
        {p.workCount > 1 && ` 외 ${p.workCount - 1}편`}
      </span>
      <span className={styles.where}>
        {[area(p.address), p.meters !== undefined && distanceText(p.meters)].filter(Boolean).join(' · ')}
      </span>
      <PlaceStat place={p} />
    </>
  );
}
