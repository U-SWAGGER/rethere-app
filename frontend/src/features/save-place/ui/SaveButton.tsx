import type { VisitState } from '@/shared/api';
import { Icon } from '@/shared/ui';
import type { Saved } from '../model/useSaved';
import styles from './SaveButton.module.css';

type Props = { place: { id: number; name: string; visitState: VisitState }; saved: Saved; className?: string };

// 장소를 "저장한 곳"에 넣고 뺀다. 없어진 촬영지는 새로 저장하지 않고, 이미 저장했으면 뺄 수 있다
export function SaveButton({ place: p, saved, className = '' }: Props) {
  const on = saved.has(p.id);
  if (!on && p.visitState === 'GONE') return null;
  return (
    <button
      type="button"
      className={`${styles.save} ${className}`}
      aria-pressed={on}
      aria-label={`${p.name} 저장`}
      disabled={!saved.ready}
      onClick={() => saved.save(p.id, !on)}
    >
      <Icon name="bookmark" size={20} stroke={1.6} />
    </button>
  );
}

/** 저장한 결과. 화면 낭독기가 읽을 수 있게 글이 없을 때도 자리를 둔다 */
export function SaveNote({ placeId, saved }: { placeId: number; saved: Saved }) {
  const note = saved.note?.placeId === placeId ? saved.note : undefined;
  return (
    <span role="status" className={styles.note} data-error={note?.error}>
      {note?.text}
    </span>
  );
}
