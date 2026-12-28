// 리뷰 사진. 누르면 새 창에서 크게 본다. 없으면 아무것도 그리지 않는다
export default function Photos({ ids, name, from = 0 }: { ids: number[]; name: string; from?: number }) {
  if (ids.length <= from) return null;
  return (
    <div className="phs">
      {ids.slice(from).map((id, i) => (
        <Photo key={id} id={id} alt={`${name} 사진 ${from + i + 1}`} />
      ))}
    </div>
  );
}

export const Photo = ({ id, alt }: { id: number; alt: string }) => (
  <a className="ph" href={`/api/photos/${id}`} target="_blank" rel="noreferrer">
    <img src={`/api/photos/${id}`} alt={alt} loading="lazy" />
  </a>
);
