import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../api';
import type { SearchPlace, SearchResult, WorkItem, WorkList } from '../api';
import { area } from '../area';
import PlaceStat from '../components/PlaceStat';
import SearchBox from '../components/SearchBox';
import WorkCard from '../components/WorkCard';

// 찾기 전에 눌러 보는 말. 초기 데이터에 있는 작품과 지역이다
const TRY = ['도깨비', '미스터 션샤인', '인천', '강릉'];
// 작품은 처음에 두 줄만 그리고, "더 보기"를 누를 때마다 늘린다. "서울"로 찾으면 150편이 넘는다
const FIRST_WORKS = 10;
const MORE_WORKS = 20;
const TABS = [
  { key: '', label: '전체' },
  { key: 'works', label: '작품' },
  { key: 'places', label: '장소' },
] as const;

// 찾기. 찾은 말(q)과 고른 칸(t)은 주소에만 둔다. 그래서 새로고침하거나 뒤로 가도 그대로다
export default function Search() {
  const [params, setParams] = useSearchParams();
  const q = (params.get('q') ?? '').trim();
  const tab = TABS.find((t) => t.key === params.get('t'))?.key ?? '';
  const [found, setFound] = useState<{ q: string; result: SearchResult }>();
  const [failed, setFailed] = useState(false);
  const [tries, setTries] = useState(0);
  const [shownWorks, setShownWorks] = useState(FIRST_WORKS);

  useEffect(() => {
    if (!q) return;
    let old = false;
    setFailed(false);
    setShownWorks(FIRST_WORKS);
    api<SearchResult>(`/api/search?q=${encodeURIComponent(q)}`)
      // 빨리 다시 찾으면 앞의 답이 늦게 올 수 있다
      .then((result) => !old && setFound({ q, result }))
      .catch(() => !old && setFailed(true));
    return () => {
      old = true;
    };
  }, [q, tries]);

  const result = found?.q === q ? found.result : undefined;
  const go = (word: string) => setParams({ q: word });

  return (
    <div className="sch wrap">
      <title>{q ? `‘${q}’ 찾기 | Re:There` : '찾기 | Re:There'}</title>
      <h1>무엇을 찾고 있나요?</h1>
      <SearchBox id="sq" label="작품이나 장소 이름" placeholder="작품이나 장소 이름" value={q} onSubmit={go} autoFocus={!q} />
      {!q && <Idle onPick={go} />}
      {q && failed && (
        <div className="empty">
          <p>찾지 못했어요. 잠시 뒤에 다시 해 주세요.</p>
          <button className="btn sec2" onClick={() => setTries(tries + 1)}>
            다시 찾기
          </button>
        </div>
      )}
      {q && !failed && !result && (
        <p className="sch-wait" aria-busy="true">
          찾는 중이에요
        </p>
      )}
      {result && result.works.length + result.places.length === 0 && <None q={q} />}
      {result && result.works.length + result.places.length > 0 && (
        <>
          <div className="sch-bar">
            <div className="chips" role="group" aria-label="나눠 보기">
              {TABS.map((t) => (
                <button
                  key={t.key}
                  className="chip"
                  aria-pressed={tab === t.key}
                  onClick={() => setParams(t.key ? { q, t: t.key } : { q }, { replace: true, preventScrollReset: true })}
                >
                  {t.label}{' '}
                  <span className="chip-n">
                    {t.key === 'works'
                      ? result.works.length
                      : t.key === 'places'
                        ? result.places.length
                        : result.works.length + result.places.length}
                  </span>
                </button>
              ))}
            </div>
            {result.places.length > 0 && (
              <Link className="btn sec2" to={`/map?q=${encodeURIComponent(q)}`}>
                지도에서 보기
              </Link>
            )}
          </div>
          {tab !== 'places' && result.works.length > 0 && (
            <section className="sch-sec">
              <h2>작품</h2>
              <div className="g5">
                {result.works.slice(0, shownWorks).map((w) => (
                  <WorkCard key={w.id} work={w} />
                ))}
              </div>
              {result.works.length > shownWorks && (
                <button className="btn sec2 sch-more" onClick={() => setShownWorks(shownWorks + MORE_WORKS)}>
                  작품 더 보기 ({result.works.length - shownWorks}편 남음)
                </button>
              )}
            </section>
          )}
          {tab !== 'works' && result.places.length > 0 && (
            <section className="sch-sec">
              <h2>장소</h2>
              <ul className="srows">
                {result.places.map((p) => (
                  <PlaceRow key={p.placeId} place={p} />
                ))}
              </ul>
            </section>
          )}
          {/* 고른 칸에 결과가 없을 때 */}
          {tab === 'works' && result.works.length === 0 && <p className="sch-wait">찾은 작품이 없어요.</p>}
          {tab === 'places' && result.places.length === 0 && <p className="sch-wait">찾은 장소가 없어요.</p>}
        </>
      )}
    </div>
  );
}

// 장소는 사진이 아직 없어서 카드 대신 줄로 보여준다. 촬영한 작품은 모두 적고(docs/11), 찾은 작품이 앞이다. 길면 두 줄에서 자른다
function PlaceRow({ place: p }: { place: SearchPlace }) {
  const where = area(p.address);
  return (
    <li>
      <Link className="srow" to={`/places/${p.placeId}`}>
        <strong>{p.name}</strong>
        <span className="sub">
          {where && `${where} · `}
          {p.works.map((w) => w.title).join(', ')}
        </span>
        <PlaceStat place={p} />
      </Link>
    </li>
  );
}

function Idle({ onPick }: { onPick: (word: string) => void }) {
  const [top, setTop] = useState<WorkItem[]>([]);
  useEffect(() => {
    api<WorkList>('/api/works?sort=places')
      .then((list) => setTop(list.items.slice(0, 5)))
      .catch(() => {});
  }, []);

  return (
    <>
      <div className="chips sch-try">
        {TRY.map((word) => (
          <button key={word} className="chip" onClick={() => onPick(word)}>
            {word}
          </button>
        ))}
      </div>
      {top.length > 0 && (
        <section className="sch-top">
          <div className="sch-head">
            <h2>촬영지가 많은 작품</h2>
            <span className="sch-line" />
            <Link className="more" to="/works">
              모두 보기
            </Link>
          </div>
          <div className="g5">
            {top.map((w) => (
              <WorkCard key={w.id} work={w} />
            ))}
          </div>
        </section>
      )}
    </>
  );
}

// 촬영지 찾기 요청(#64)은 최종발표 범위라 그때 단추를 붙인다
function None({ q }: { q: string }) {
  return (
    <div className="snone">
      <h2>
        ‘{q}’ 촬영지는
        <br />
        아직 등록되지 않았어요
      </h2>
      <p className="sub">띄어쓰기나 이름을 바꿔 찾아보거나, 작품 목록에서 둘러보세요.</p>
      <Link className="btn sec2" to="/works">
        작품 모두 보기
      </Link>
    </div>
  );
}
