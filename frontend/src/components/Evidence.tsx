import { Link } from 'react-router';
import type { PlaceDetail } from '../api';

// 데이터의 유형을 화면의 글자로 바꾼다. 확인 아이콘의 비공식(관리자가 확인한 곳)과 헷갈리지 않게 비공식이라고 적지 않는다
const TYPE_TEXT: Record<string, string> = { 공식: '공식 자료', 비공식: '그 밖의 자료' };

// 어떻게 확인했나요. 근거는 유형, 날짜, 링크로만 보여주고 기사 제목이나 문장을 옮기지 않는다.
// 위치를 공개하지 않는 장소에서는 부르지 않는다
export default function Evidence({ place }: { place: PlaceDetail }) {
  const { works, status } = place;
  const sources = works.flatMap((w) => w.sources.map((s) => ({ ...s, work: w.title })));
  return (
    <section id="pl-src">
      <h2>어떻게 확인했나요?</h2>
      {sources.length === 0 && <p>출처를 찾고 있어요.</p>}
      {sources.length > 0 && (
        <ul>
          {sources.map((s, i) => (
            <li key={i}>
              {/* 작품이 여러 편이면 어느 작품의 근거인지 알 수 있게 한다 */}
              {works.length > 1 ? s.work : '촬영지 근거'} <i>/</i>{' '}
              <a href={s.url} target="_blank" rel="noopener noreferrer">
                {TYPE_TEXT[s.type] ?? s.type}
                {s.publishedOn && ` · ${s.publishedOn}`}
              </a>
            </li>
          ))}
        </ul>
      )}
      {status.lastCheckedOn && (
        <p>
          방문 상태 근거 <i>/</i> 방문 리뷰 · {status.lastCheckedOn}
        </p>
      )}
      <Link to="/rule">확인 기준 보기 →</Link>
    </section>
  );
}
