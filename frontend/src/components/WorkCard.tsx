import { Link } from 'react-router';
import type { WorkItem } from '../api';

// 작품 카드. 그림은 사용 조건을 확인할 때까지 쓰지 않고, 공개 연도를 윤곽선으로 보여준다. 연도를 모르면 물음표다
export default function WorkCard({ work }: { work: WorkItem }) {
  return (
    <article className="wcard">
      <div className="wcard-im">
        <span aria-hidden="true">{work.year ?? '?'}</span>
      </div>
      <h3>
        <Link to={`/works/${work.id}`}>{work.title}</Link>
      </h3>
      <p>
        {work.type}
        {work.year && ` · ${work.year}`} <i>/</i> 촬영지 {work.placeCount}곳
      </p>
    </article>
  );
}
