import { useEffect, useState } from 'react';
import { api } from '../api';
import type { WorkItem, WorkList } from '../api';
import WorkCard from '../components/WorkCard';

// 작품 목록. 거르기, 정렬, 쪽 나누기는 #10에서 더한다
export default function Works() {
  const [works, setWorks] = useState<WorkItem[]>();
  const [failed, setFailed] = useState(false);

  const load = () => {
    setFailed(false);
    api<WorkList>('/api/works')
      .then((list) => setWorks(list.items))
      .catch(() => setFailed(true));
  };
  useEffect(load, []);

  return (
    <div className="wk wrap">
      <title>작품 | Re:There</title>
      <p className="pl-kick">SCENE → PLACE</p>
      <h1>작품</h1>
      <p className="pl-lead">기억에 남은 장면에서 실제 그 장소까지</p>
      {failed ? (
        <div className="empty" role="alert">
          <p className="h3">작품을 불러오지 못했어요</p>
          <p className="sub">잠시 뒤에 다시 시도해 주세요.</p>
          <button className="btn sec2" onClick={load}>
            다시 불러오기
          </button>
        </div>
      ) : !works ? (
        <p className="wk-n">불러오고 있어요.</p>
      ) : works.length === 0 ? (
        <div className="empty">
          <p className="h3">아직 보여줄 작품이 없어요</p>
          <p className="sub">작품과 촬영지를 준비하고 있어요.</p>
        </div>
      ) : (
        <>
          <p className="wk-n">작품 {works.length}편</p>
          <div className="g5">
            {works.map((w) => (
              <WorkCard key={w.id} work={w} />
            ))}
          </div>
        </>
      )}
    </div>
  );
}
