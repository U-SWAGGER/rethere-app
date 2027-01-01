import styles from './Photos.module.css';

// 리뷰 사진. 누르면 새 창에서 크게 본다. 없으면 아무것도 그리지 않는다
export function Photos({ ids, name }: { ids: number[]; name: string }) {
  if (!ids.length) return null;
  return (
    <div className={styles.photos}>
      {ids.map((id, i) => (
        <a key={id} href={`/api/photos/${id}`} target="_blank" rel="noreferrer">
          <img src={`/api/photos/${id}`} alt={`${name} 사진 ${i + 1}`} loading="lazy" />
        </a>
      ))}
    </div>
  );
}
