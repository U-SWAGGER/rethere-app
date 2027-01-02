import { WorkCard } from '@/entities/work';
import { Button, Chips, FilterInput, Icon, Notice } from '@/shared/ui';
import { useWorks } from '../model/useWorks';
import { DECADES, SORTS, TYPES } from '../model/workFilter';
import Pager from './Pager';
import styles from './Works.module.css';

const TYPE_CHIPS = [{ value: '', label: '전체' }, ...TYPES.map((t) => ({ value: t, label: t }))];
const DECADE_CHIPS = [{ value: '', label: '모든 시기' }, ...DECADES];

// 작품 목록
export function Works() {
  const { filter, list, failed, pages, picked, change, clear, retry } = useWorks();

  return (
    <div className={styles.page}>
      <title>작품 | Re:There</title>
      <h1>작품</h1>
      <p className={styles.lead}>드라마와 영화의 촬영지를 모았어요.</p>

      <div className={styles.tools}>
        <p className={styles.count} role="status">
          {failed ? '' : list ? `작품 ${list.total}편` : '불러오고 있어요.'}
        </p>
        <div className={styles.search}>
          <Icon name="search" size={19} />
          <FilterInput
            label="작품 이름으로 찾기"
            placeholder="작품 이름으로 찾기"
            value={filter.q}
            onChange={(q) => change({ q }, true)}
          />
        </div>
        <div className={styles.chips}>
          <Chips label="종류로 거르기" options={TYPE_CHIPS} value={filter.type} onChange={(type) => change({ type })} />
          <Chips label="시기로 거르기" options={DECADE_CHIPS} value={filter.decade} onChange={(decade) => change({ decade })} />
        </div>
        <select
          className={styles.sort}
          aria-label="정렬"
          value={filter.sort}
          onChange={(e) => change({ sort: e.target.value })}
        >
          {SORTS.map((s) => (
            <option key={s.value} value={s.value}>
              {s.label}
            </option>
          ))}
        </select>
      </div>

      {failed ? (
        <Notice alert title="작품을 불러오지 못했어요" action={<Button onClick={retry}>다시 불러오기</Button>}>
          잠시 뒤에 다시 시도해 주세요.
        </Notice>
      ) : (
        <>
          {list?.total === 0 &&
            (picked ? (
              <Notice title="조건에 맞는 작품이 없어요" action={<Button onClick={clear}>조건 지우기</Button>}>
                이름을 짧게 적거나 조건을 줄여 보세요.
              </Notice>
            ) : (
              <Notice title="아직 보여줄 작품이 없어요">작품과 촬영지를 준비하고 있어요.</Notice>
            ))}
          {list && (
            <ul className={styles.list}>
              {list.items.map((w) => (
                <li key={w.id}>
                  <WorkCard work={w} />
                </li>
              ))}
            </ul>
          )}
          {pages > 1 && <Pager filter={filter} pages={pages} />}
        </>
      )}
    </div>
  );
}
