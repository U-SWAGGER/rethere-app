import { Link } from 'react-router';
import { checkedAgo, CheckMark, STATE_TONE, stateText } from '@/entities/place';
import { SaveButton, SaveNote } from '@/features/save-place';
import type { Saved } from '@/features/save-place';
import type { WorkPlace } from '@/shared/api';
import { Icon } from '@/shared/ui';
import styles from './SceneCard.module.css';

// 촬영지 하나. 카드 전체를 누를 수 있지만 링크는 이름 하나다. 확인 표시와 저장은 따로 눌린다
export default function SceneCard({ place: p, saved }: { place: WorkPlace; saved: Saved }) {
  return (
    <article className={styles.card}>
      <div className={styles.name}>
        <h3>
          <Link to={`/places/${p.id}`}>{p.name}</Link>
        </h3>
        {p.check && <CheckMark check={p.check} />}
      </div>
      <p className={styles.state}>
        <strong data-s={STATE_TONE[p.visitState]}>{stateText(p)}</strong>
        {p.lastCheckedOn && <span title={p.lastCheckedOn}>{checkedAgo(p.lastCheckedOn)}</span>}
      </p>
      {p.scenes.map((s, i) => (
        <p key={i}>{s}</p>
      ))}
      {!p.locationOpen && <p>정확한 위치를 공개하지 않는 곳이에요.</p>}
      {p.address && (
        <p className={styles.address}>
          <Icon name="map-pin" size={16} stroke={1.7} />
          {p.address}
        </p>
      )}
      <SaveNote placeId={p.id} saved={saved} />
      <SaveButton place={p} saved={saved} className={styles.save} />
    </article>
  );
}
