import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api';
import type { WorkList } from '../api';

// 작품 목록. 카드와 빈 화면의 디자인은 #9의 두 번째 PR에서 입힌다
export default function Works() {
  const [works, setWorks] = useState<WorkList['items']>();
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    api<WorkList>('/api/works')
      .then((list) => setWorks(list.items))
      .catch(() => setFailed(true));
  }, []);

  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>작품 | Re:There</title>
      <h1>작품</h1>
      {failed ? (
        <p role="alert">작품을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.</p>
      ) : !works ? (
        <p className="sub">불러오고 있어요.</p>
      ) : works.length === 0 ? (
        <p className="sub">아직 보여줄 작품이 없어요.</p>
      ) : (
        <ul>
          {works.map((w) => (
            <li key={w.id} style={{ marginTop: '20px' }}>
              <h2>
                <Link to={`/works/${w.id}`}>{w.title}</Link>
              </h2>
              <p className="sub">
                {[w.type, w.year, `촬영지 ${w.placeCount}곳`].filter(Boolean).join(' · ')}
              </p>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
