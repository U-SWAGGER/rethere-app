import { Link, useNavigate } from 'react-router';
import type { PlaceItem, WorkItem } from '../api';
import { area } from '../area';
import { useAuth } from '../auth';
import PlaceStat from '../components/PlaceStat';
import SearchBox from '../components/SearchBox';
import WorkCard from '../components/WorkCard';
import { whichHome } from '../homePicks';
import { TRY_WORDS } from '../tryWords';
import { useHomeData } from '../useHomeData';
import Landing from './Landing';

// 첫 화면. 로그인 전에는 랜딩, 가입한 사람에게는 홈을 보여준다
export default function Home() {
  const { me } = useAuth();
  const kind = whichHome(me);
  return (
    <>
      <title>Re:There 다시 그곳에</title>
      {kind === 'wait' && <div className="hm-wait" aria-busy="true" />}
      {kind === 'landing' && <Landing />}
      {kind === 'home' && <MemberHome />}
    </>
  );
}

// 위의 큰 자리 1편과 옆의 2편, 아래 "다시 보고 싶은 작품" 4편이 겹치지 않게 7편을 받는다
function MemberHome() {
  const navigate = useNavigate();
  const data = useHomeData(7, 4);
  const works = data?.works ?? [];
  const [lead, ...rest] = works;
  const picks = rest.slice(0, 2);
  const more = rest.slice(2);
  const [main, ...others] = data?.places ?? [];
  const find = (q: string) => navigate(`/search?q=${encodeURIComponent(q)}`);

  return (
    <div className="hm">
      <section className={lead ? 'wrap hm-top' : 'wrap hm-top hm-solo'}>
        <div>
          <p className="pl-kick">SCENE → PLACE</p>
          <h1>
            다시
            <br /> 그곳에
          </h1>
          <p className="pl-lead">
            다시 보고 싶은 드라마와 영화,
            <br />그 장소는 지금 어떤 모습일까요?
          </p>
          <SearchBox id="hq" label="작품이나 장소 이름으로 찾기" placeholder="작품이나 장소 이름으로 찾기" value="" onSubmit={find} />
          <div className="chips hm-try">
            {TRY_WORDS.map((word) => (
              <button key={word} className="chip" onClick={() => find(word)}>
                {word}
              </button>
            ))}
          </div>
        </div>
        {lead && (
          <div>
            <figure className="pl-hero">
              <i />
              <i />
              <i />
              <i />
              <span className="pl-tag">PLACE / NOW</span>
              <Link
                className="pl-photo hm-photo"
                to={main ? `/places/${main.placeId}` : `/works/${lead.id}`}
                aria-label={`${lead.title} 촬영지 보기`}
              >
                <span className="wk-year" aria-hidden="true">
                  {lead.year ?? '?'}
                </span>
              </Link>
              <figcaption>
                {lead.title}
                {lead.year && ` · ${lead.year}`}
                {main && ` → ${main.name}`}
              </figcaption>
            </figure>
            {picks.length > 0 && (
              <div className="hm-picks">
                {picks.map((w) => (
                  <Link key={w.id} to={`/works/${w.id}`} aria-label={`${w.title} 촬영지 보기`}>
                    <span aria-hidden="true">{w.year ?? '?'}</span>
                    <span>
                      <b>{w.title}</b>
                      <small>
                        {w.type}
                        {w.year && ` · ${w.year}`}
                      </small>
                    </span>
                  </Link>
                ))}
              </div>
            )}
          </div>
        )}
      </section>
      {more.length > 0 && <Again works={more} />}
      {main && lead && <Now main={main} others={others} work={lead} />}
      {/* 촬영지 찾기 요청(#64) 단추는 중간발표에서 숨긴다 [결정, 2026-12-28]. 발표 뒤에 /request로 가는 단추를 붙인다 */}
    </div>
  );
}

function Head({ title, to }: { title: string; to: string }) {
  return (
    <div className="sch-head">
      <h2 className="hm-h2">{title}</h2>
      <span className="sch-line" />
      <Link className="more" to={to}>
        더보기
      </Link>
    </div>
  );
}

function Again({ works }: { works: WorkItem[] }) {
  return (
    <section className="wrap hm-sec">
      <Head title="다시 보고 싶은 작품" to="/works" />
      <div className="g4">
        {works.map((w) => (
          <WorkCard key={w.id} work={w} />
        ))}
      </div>
    </section>
  );
}

// 디자인은 사람이 고른 한 곳의 글을 적는 자리다. 누가 고를지 정하기 전에는 고른 작품의 장소와 그 데이터를 보여준다
function Now({ main, others, work }: { main: PlaceItem; others: PlaceItem[]; work: WorkItem }) {
  return (
    <section className="wrap hm-sec">
      <Head title="지금, 그 자리" to={`/map?work=${work.id}`} />
      <div className={others.length ? 'now' : 'now hm-one'}>
        <article className="hm-box fea">
          <div className="pt">
            <span className="loc">{area(main.address)}</span>
            <span className="hm-word" aria-hidden="true">
              {main.name}
            </span>
          </div>
          <div>
            <span className="hm-pill">
              {work.type} ‘{work.title}’
            </span>
            <h3>{main.name}</h3>
            <PlaceStat place={main} />
            <Link className="hm-go" to={`/places/${main.placeId}`}>
              자세히 보기
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <path d="M4 12h15M13 6l6 6-6 6" />
              </svg>
            </Link>
          </div>
        </article>
        {others.length > 0 && (
          <ul className="hm-box hm-minis">
            {others.map((p) => (
              <li key={p.placeId} className="mini">
                <div>
                  <h3>
                    <Link to={`/places/${p.placeId}`}>{p.name}</Link>
                  </h3>
                  <p className="sub">{area(p.address)}</p>
                </div>
                <PlaceStat place={p} />
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
