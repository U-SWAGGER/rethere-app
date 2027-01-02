import { Link } from 'react-router';
import { checkedAgo, CheckMark, STATE_TONE, stateText } from '@/entities/place';
import { SaveButton, SaveNote } from '@/features/save-place';
import type { Saved } from '@/features/save-place';
import type { WorkDetail, WorkPlace } from '@/shared/api';
import { Icon } from '@/shared/ui';
import { nearArea } from '../model/nearArea';
import { SPARK } from '../model/spark';
import styles from './SceneCard.module.css';

type Props = { place: WorkPlace; work: WorkDetail; no: number; saved: Saved };

// 추천 촬영지 하나. 사진 자리에는 이름의 첫 글자를 둔다. 전체를 누를 수 있지만 링크는 이름 하나다
export default function SceneCard({ place: p, work, no, saved }: Props) {
  const where = nearArea(p.address);
  // 방금 저장했을 때만 반짝인다
  const just = saved.has(p.id) && saved.note?.placeId === p.id && !saved.note.error;
  return (
    <article className={styles.card}>
      <span className={styles.letter} aria-hidden="true">
        {[...p.name][0]}
      </span>
      <div className={styles.top}>
        <span className={styles.no} title={`${work.type} ‘${work.title}’`}>
          SCENE {String(no).padStart(3, '0')}
        </span>
        <span className={styles.save} data-just={just}>
          <SaveButton place={p} saved={saved} icon="heart" className={styles.heart} />
          {just &&
            [24, 12, 9].map((size) => (
              <svg key={size} className={styles.glint} width={size} height={size} viewBox="0 0 24 24" aria-hidden="true">
                <path d={SPARK} fill="currentColor" />
              </svg>
            ))}
        </span>
      </div>
      <div className={styles.text}>
        <h3>
          <Link to={`/places/${p.id}`}>{p.name}</Link>
        </h3>
        {where && (
          <p>
            <svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
              <path
                fillRule="evenodd"
                d="M12 1.5a8.5 8.5 0 0 0-8.5 8.5c0 6 8.5 13 8.5 13s8.5-7 8.5-13A8.5 8.5 0 0 0 12 1.5zm0 11.5a3.2 3.2 0 1 1 0-6.4 3.2 3.2 0 0 1 0 6.4z"
              />
            </svg>
            {where}
          </p>
        )}
        <div className={styles.state} data-s={STATE_TONE[p.visitState]}>
          {stateText(p)}
          {p.lastCheckedOn && <span title={p.lastCheckedOn}>{checkedAgo(p.lastCheckedOn)}</span>}
          {p.check && (
            <span className={styles.check}>
              <CheckMark check={p.check} />
            </span>
          )}
          <Icon name="arrow-right" size={17} stroke={1.6} />
        </div>
        <SaveNote placeId={p.id} saved={saved} />
      </div>
    </article>
  );
}
