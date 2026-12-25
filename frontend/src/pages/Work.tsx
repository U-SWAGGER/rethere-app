import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api, ApiError } from '../api';
import type { VisitState, WorkDetail, WorkPlace } from '../api';
import { checkedAgo } from '../checkedAgo';
import CheckMark from '../components/CheckMark';
import NotFound from './NotFound';

// 상태별 수와 거르기에서 묶는 단위. 없어진 곳은 갈 수 없는 곳에 넣는다
const GROUPS: { label: string; tone: string; states: VisitState[] }[] = [
  { label: '지금 갈 수 있는 곳', tone: 'ok', states: ['OPEN'] },
  { label: '확인 중', tone: 'wait', states: ['WAITING'] },
  { label: '갈 수 없는 곳', tone: 'gone', states: ['BLOCKED', 'GONE'] },
];

function stateText(p: WorkPlace) {
  if (p.visitState === 'OPEN') return p.access === '유료·예약' ? '방문 가능 (유료·예약)' : '방문 가능';
  if (p.visitState === 'WAITING') return '확인 중';
  if (p.visitState === 'GONE') return '없어진 촬영지';
  return p.access === '불가' ? '방문 불가' : p.access;
}

// 작품 상세. 검색엔진에 나와야 하는 화면이다. 지도 칸은 #14, 담기 버튼은 #39에서 붙인다
export default function Work() {
  const { workId } = useParams();
  // 다른 작품으로 옮기면 거르기와 앞의 내용을 비우고 새로 시작한다
  return <Detail key={workId} workId={workId!} />;
}

function Detail({ workId }: { workId: string }) {
  const [work, setWork] = useState<WorkDetail>();
  const [failure, setFailure] = useState<'missing' | 'error'>();
  const [picked, setPicked] = useState<string>();

  const load = () => {
    setFailure(undefined);
    api<WorkDetail>(`/api/works/${encodeURIComponent(workId)}`)
      .then(setWork)
      // 번호가 아닌 주소는 400이다. 없는 작품과 똑같이 다룬다
      .catch((e) => setFailure(e instanceof ApiError && [400, 404].includes(e.status) ? 'missing' : 'error'));
  };
  useEffect(load, []);

  if (failure === 'missing') return <NotFound />;
  if (!work) {
    return (
      <div className="wk wrap">
        <title>작품 | Re:There</title>
        <Crumb />
        {failure ? (
          <div className="empty" role="alert">
            <p className="h3">작품을 불러오지 못했어요</p>
            <p className="sub">잠시 뒤에 다시 시도해 주세요.</p>
            <button className="btn sec2" onClick={load}>
              다시 불러오기
            </button>
          </div>
        ) : (
          <p className="wk-n">불러오고 있어요.</p>
        )}
      </div>
    );
  }

  const groups = GROUPS.map((g) => ({ ...g, places: work.places.filter((p) => g.states.includes(p.visitState)) }));
  const shown = groups.find((g) => g.label === picked)?.places ?? work.places;
  const count = `${work.places.length}곳`;

  return (
    <div className="wk wrap">
      <title>{`${work.title} 촬영지 | Re:There`}</title>
      <Crumb title={work.title} />
      <p className="pl-kick">SCENE → PLACE</p>
      <h1>{work.title}</h1>
      <p className="pl-lead">
        {work.type}
        {work.year && ` · ${work.year}`} → 촬영지 {count}
      </p>
      <p className="pl-stat">
        {groups.map((g, i) =>
          i === 0 ? (
            <strong key={g.label} data-s={g.places.length ? 'ok' : 'wait'}>
              {g.label} {g.places.length}
            </strong>
          ) : (
            <span key={g.label}>
              {g.label} {g.places.length}
            </span>
          ),
        )}
      </p>

      <div className="pl-grid">
        <div className="pl-main">
          <figure className="pl-hero">
            <i />
            <i />
            <i />
            <i />
            <span className="pl-tag">SCENE{work.year && ` / ${work.year}`}</span>
            <div className="pl-photo">
              <span className="wk-year" aria-hidden="true">
                {work.year ?? '?'}
              </span>
            </div>
            <figcaption>장면 사진 준비 중</figcaption>
          </figure>

          <section className="wk-list">
            <div className="pl-h">
              <h2>장면을 따라가 보세요</h2>
              <div className="wk-tabs" role="group" aria-label="상태로 거르기">
                <button onClick={() => setPicked(undefined)} aria-pressed={!picked}>
                  전체 {work.places.length}
                </button>
                {groups.map((g) => (
                  <button key={g.label} onClick={() => setPicked(g.label)} aria-pressed={picked === g.label}>
                    {g.label} {g.places.length}
                  </button>
                ))}
              </div>
            </div>
            {shown.map((p) => (
              <Scene key={p.id} place={p} />
            ))}
            {shown.length === 0 && <p className="wk-few">여기에 맞는 촬영지가 아직 없어요.</p>}
          </section>
        </div>

        <aside className="pl-side">
          <h2>이 작품을 여행으로</h2>
          <dl>
            <dt>종류</dt>
            <dd>{work.type}</dd>
            <dt>공개 연도</dt>
            <dd>{work.year ?? '확인 중'}</dd>
            <dt>촬영지</dt>
            <dd>{count}</dd>
          </dl>
        </aside>
      </div>
    </div>
  );
}

function Crumb({ title }: { title?: string }) {
  return (
    <nav className="crumb" aria-label="지금 위치">
      <Link to="/works">작품</Link>
      {title && (
        <>
          <span aria-hidden="true">&gt;</span>
          <span>{title}</span>
        </>
      )}
    </nav>
  );
}

function Scene({ place: p }: { place: WorkPlace }) {
  const tone = GROUPS.find((g) => g.states.includes(p.visitState))!.tone;
  return (
    <article className="wk-scn">
      <div className="wk-nm">
        <h3>
          <Link to={`/places/${p.id}`}>{p.name}</Link>
        </h3>
        {p.checked && <CheckMark />}
      </div>
      {p.scenes.map((s, i) => (
        <p key={i}>{s}</p>
      ))}
      {!p.locationOpen && <p>정확한 위치를 공개하지 않는 곳이에요.</p>}
      <p className="pl-stat">
        <strong data-s={tone}>{stateText(p)}</strong>
        {p.lastCheckedOn ? (
          <span title={p.lastCheckedOn}>{checkedAgo(p.lastCheckedOn)}</span>
        ) : (
          // 위치를 공개하지 않는 곳은 확인일을 주지 않으므로 아무 말도 붙이지 않는다
          p.locationOpen && p.visitState !== 'WAITING' && <span>마지막 확인일 확인 중</span>
        )}
        {p.address && <span>{p.address}</span>}
      </p>
    </article>
  );
}
