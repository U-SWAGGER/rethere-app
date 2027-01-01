import { useState } from 'react';
import { STATES } from '@/entities/place';
import { Chips, FilterInput, Icon } from '@/shared/ui';
import { countOf, regionOptions } from '../model/mapList';
import type { useMapView } from '../model/useMapView';
import styles from './Tools.module.css';

// 목록 위의 제목과 거르는 칸
export default function Tools({ v }: { v: ReturnType<typeof useMapView> }) {
  const { filter, list, here, items, change } = v;
  const [picking, setPicking] = useState(false);
  const states = STATES.map((s) => ({ value: s.value as string, label: s.label + countOf(list, !!here, s.value) }));

  return (
    <div className={styles.tools} data-v={v.view}>
      <div className={styles.head}>
        <h1>촬영지 지도</h1>
        <button type="button" className={styles.text} onClick={() => setPicking(!picking)} aria-expanded={picking}>
          {filter.region || '전국'}
          <span className={styles.hidden}>, 지역 바꾸기</span>
          <Icon name="chevron-down" size={17} />
        </button>
      </div>
      {picking && (
        <Chips
          label="지역"
          options={regionOptions(list?.regions ?? [], filter.region)}
          value={filter.region}
          onChange={(region) => {
            change({ region });
            setPicking(false);
          }}
        />
      )}
      {filter.work && (
        <div className={styles.work}>
          <span>{list?.work?.title ?? '고른 작품'} 촬영지만 보는 중</span>
          <button type="button" className={styles.text} onClick={() => change({ work: '' })}>
            모두 보기
          </button>
        </div>
      )}
      <div className={styles.search}>
        <Icon name="search" size={19} />
        <FilterInput label="지도에서 거르기" placeholder="장소, 작품, 지역" value={filter.q} onChange={(q) => change({ q }, true)} />
      </div>
      <div className={styles.states}>
        <Chips label="상태로 거르기" options={states} value={filter.state} onChange={(state) => change({ state })} />
        <button type="button" className={styles.near} onClick={v.toggleNear} disabled={v.asking} aria-pressed={!!here}>
          {v.asking ? '지금 있는 곳을 찾고 있어요' : '내 주변 1km'}
          {here && <Icon name="x" size={16} />}
        </button>
      </div>
      {here && <p className={styles.note}>지금 있는 곳에서 직선거리로 쟀어요. 내 위치는 저장하지 않아요.</p>}
      {v.askFailed && (
        <p className={styles.note} role="alert">
          {v.askFailed}
        </p>
      )}
      <div className={styles.view} role="group" aria-label="보는 방법">
        <button type="button" onClick={() => v.setView('list')} aria-pressed={v.view === 'list'}>
          목록
        </button>
        <button type="button" onClick={() => v.setView('map')} aria-pressed={v.view === 'map'}>
          지도
        </button>
      </div>
      <p className={styles.count} role="status">
        {list && !v.failed && `${here ? '내 주변 1km 안의 ' : ''}장소 ${items.length}곳`}
      </p>
    </div>
  );
}
