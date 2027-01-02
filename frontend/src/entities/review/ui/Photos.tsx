import styles from './Photos.module.css';

// 리뷰 사진. 누르면 새 창에서 크게 본다. 없으면 아무것도 그리지 않는다. 앞의 몇 장을 따로 보여 줬으면 from으로 건너뛴다
export function Photos({ ids, name, from = 0 }: { ids: number[]; name: string; from?: number }) {
  if (ids.length <= from) return null;
  return (
    <div className={styles.photos}>
      {ids.slice(from).map((id, i) => (
        <a key={id} href={`/api/photos/${id}`} target="_blank" rel="noreferrer">
          <img src={`/api/photos/${id}`} alt={`${name} 사진 ${from + i + 1}`} loading="lazy" />
        </a>
      ))}
    </div>
  );
}
