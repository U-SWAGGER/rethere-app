import { Link } from 'react-router';
import { area, PlaceStat } from '@/entities/place';
import { Button, ButtonLink, Chips, Icon, Notice } from '@/shared/ui';
import { usePlaceIndex } from '../model/usePlaceIndex';
import styles from './PlaceIndex.module.css';
import Section from './Section';

// 처음 보여주는 수. 더 보려면 지도로 간다
const SHOWN = 6;

// 지역과 "방문 가능한 곳만"으로 고르는 장소
export default function PlaceIndex() {
  const s = usePlaceIndex();
  const { region, open, items } = s;
  // 처음 받기 전이나 받지 못했으면 칸을 통째로 숨긴다
  if (!s.regions) return null;

  return (
    <Section title="가까운 장면부터 찾아볼까요?" to={s.mapLink} more={region ? `${region} 촬영지 지도` : '전국 촬영지 지도'}>
      <div className={styles.bar}>
        <Chips
          label="지역 고르기"
          options={['', ...s.regions].map((r) => ({ value: r, label: r || '전체' }))}
          value={region}
          onChange={s.setRegion}
        />
        <button type="button" className={styles.open} aria-pressed={open} onClick={() => s.setOpen(!open)}>
          <span aria-hidden="true">{open && <Icon name="check" size={16} />}</span>
          방문 가능한 곳만
        </button>
      </div>
      {s.failed && !items && (
        <p className={styles.wait} role="status">
          장소를 받지 못했어요. 잠시 뒤에 다시 해 주세요.
        </p>
      )}
      {!s.failed && !items && (
        <p className={styles.wait} role="status">
          찾는 중이에요
        </p>
      )}
      {items?.length === 0 && (
        <div className={styles.none}>
          <Notice
            title={open ? '방문할 수 있다고 확인된 곳이 아직 없어요.' : '아직 이 지역에 기록된 장면이 없어요.'}
            action={<Button onClick={s.reset}>모든 촬영지 보기</Button>}
          >
            고른 조건을 지우고 다시 볼 수 있어요.
          </Notice>
        </div>
      )}
      {items && items.length > 0 && (
        <ul className={styles.list}>
          {items.slice(0, SHOWN).map((p) => (
            <li key={p.placeId}>
              <Link to={`/places/${p.placeId}`}>
                <strong>{p.name}</strong>
                <span>{[area(p.address), p.works[0]?.title].filter(Boolean).join(' · ')}</span>
                <PlaceStat place={p} />
              </Link>
            </li>
          ))}
        </ul>
      )}
      {items && items.length > SHOWN && (
        <div className={styles.more}>
          <ButtonLink to={s.mapLink}>{items.length - SHOWN}곳 더 지도에서 보기</ButtonLink>
        </div>
      )}
    </Section>
  );
}
