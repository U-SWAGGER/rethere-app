import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { TRY_WORDS } from '@/features/search';
import { api } from '@/shared/api';
import type { WorkItem, WorkList } from '@/shared/api';
import { Icon } from '@/shared/ui';
import { WorkRow } from './Rows';
import styles from './Search.module.css';

// 찾기 전. 눌러 보는 말과 촬영지가 많은 작품. 작품을 받지 못하면 그 칸을 숨긴다
export default function Idle({ onPick }: { onPick: (word: string) => void }) {
  const [top, setTop] = useState<WorkItem[]>([]);
  useEffect(() => {
    api<WorkList>('/api/works?sort=places')
      .then((list) => setTop(list.items.slice(0, 5)))
      .catch(() => {});
  }, []);

  return (
    <>
      <div className={styles.words}>
        {TRY_WORDS.map((word) => (
          <button key={word} type="button" onClick={() => onPick(word)}>
            {word}
          </button>
        ))}
      </div>
      {top.length > 0 && (
        <section className={styles.section}>
          <div className={styles.head}>
            <h2>촬영지가 많은 작품</h2>
            <Link to="/works">
              모두 보기
              <Icon name="chevron-right" size={18} />
            </Link>
          </div>
          <ul className={styles.list}>
            {top.map((w) => (
              <WorkRow key={w.id} work={w} />
            ))}
          </ul>
        </section>
      )}
    </>
  );
}
