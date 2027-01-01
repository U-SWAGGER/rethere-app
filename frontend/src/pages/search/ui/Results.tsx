import type { SearchResult } from '@/shared/api';
import { Button, ButtonLink, Chips, Icon } from '@/shared/ui';
import { tabs } from '../model/searchView';
import type { useSearch } from '../model/useSearch';
import { PlaceRow, WorkRow } from './Rows';
import styles from './Search.module.css';

// 찾은 것. 작품과 장소로 나눠 본다
export default function Results({ s, result }: { s: ReturnType<typeof useSearch>; result: SearchResult }) {
  const { q, tab, shownWorks } = s;
  const { works, places } = result;

  return (
    <>
      <div className={styles.bar}>
        <Chips label="나눠 보기" options={tabs(result)} value={tab} onChange={s.pick} />
        {places.length > 0 && (
          <ButtonLink to={`/map?q=${encodeURIComponent(q)}`}>
            <Icon name="map" size={18} />
            지도에서 보기
          </ButtonLink>
        )}
      </div>
      {tab !== 'places' && works.length > 0 && (
        <section className={styles.section}>
          <h2>작품</h2>
          <ul className={styles.list}>
            {works.slice(0, shownWorks).map((w) => (
              <WorkRow key={w.id} work={w} />
            ))}
          </ul>
          {works.length > shownWorks && (
            <Button className={styles.more} onClick={s.more}>
              작품 더 보기 ({works.length - shownWorks}편 남음)
            </Button>
          )}
        </section>
      )}
      {tab !== 'works' && places.length > 0 && (
        <section className={styles.section}>
          <h2>장소</h2>
          <ul className={styles.list}>
            {places.map((p) => (
              <PlaceRow key={p.placeId} place={p} />
            ))}
          </ul>
        </section>
      )}
      {/* 고른 칸에 결과가 없을 때 */}
      {tab === 'works' && works.length === 0 && <p className={styles.wait}>찾은 작품이 없어요.</p>}
      {tab === 'places' && places.length === 0 && <p className={styles.wait}>찾은 장소가 없어요.</p>}
    </>
  );
}
