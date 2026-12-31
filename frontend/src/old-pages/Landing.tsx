import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { api } from '../api';
import type { PlaceItem, PlaceList, WorkItem } from '../api';
import { area } from '../area';
import SearchBox from '../components/SearchBox';
import { pageQuery } from '../placeFilter';
import { TRY_WORDS } from '../tryWords';
import { useHomeData } from '../useHomeData';
import { stateText } from '../visitState';

// 장소 칸에 처음 보여주는 수. 더 보려면 지도로 간다
const PLACES = 6;
const two = (n: number) => String(n).padStart(2, '0');

// 로그인 전 첫 화면. 그림은 사용 조건을 확인할 때까지 쓰지 않고, 사진 자리에는 이름을 크게 적는다
export default function Landing() {
  const navigate = useNavigate();
  const data = useHomeData(4, 2);
  const [main, inset] = data?.places ?? [];
  const lead = data?.works[0];
  const find = (q: string) => navigate(`/search?q=${encodeURIComponent(q)}`);

  return (
    <div className="landing-home">
      <section className="lh-hero">
        <div className="lh-hero-top wrap">
          <span>
            RE:THERE <i>/</i> VISUAL ARCHIVE
          </span>
          <span>다시 그곳에</span>
        </div>
        <div className={main ? 'lh-hero-grid wrap' : 'lh-hero-grid lh-solo wrap'}>
          <div className="lh-copy">
            <p className="lh-index">
              <span className="lh-index-dot" /> 장면을 채집하는 여행
            </p>
            <h1>
              화면을 지나
              <br />
              <em>그 장소</em>까지.
            </h1>
            <p className="lh-lead">
              오래 기억하고 싶은 장면이 있나요?
              <br />
              화면 밖으로 나와, 지금의 그 자리를 찾아갑니다.
            </p>
            <div className="lh-search-area">
              <SearchBox
                id="hq"
                label="작품이나 장소 이름으로 찾기"
                placeholder="작품이나 장소 이름을 입력해 보세요"
                value=""
                onSubmit={find}
              />
              <div className="lh-quick-search">
                <span>이렇게 찾아보세요</span>
                {TRY_WORDS.map((word) => (
                  <button key={word} onClick={() => find(word)}>
                    {word}
                    <span aria-hidden="true">↗</span>
                  </button>
                ))}
              </div>
            </div>
          </div>
          {main && lead && <Collage main={main} inset={inset} work={lead} />}
        </div>
        <div className="lh-scroll-mark wrap">
          <span>SCROLL TO EXPLORE</span>
          <i aria-hidden="true">↓</i>
          <span>아래에서 더 많은 기록을 만나보세요</span>
        </div>
      </section>

      {data && data.works.length > 0 && <Works works={data.works} />}
      {inset && lead && <Location place={inset} work={lead} />}
      <PlaceIndex />
      {/* 촬영지 찾기 요청(#64) 단추는 중간발표에서 숨긴다 [결정, 2026-12-28]. 발표 뒤에 /request로 가는 단추를 붙인다 */}
    </div>
  );
}

function Collage({ main, inset, work }: { main: PlaceItem; inset?: PlaceItem; work: WorkItem }) {
  return (
    <div className={inset ? 'lh-collage' : 'lh-collage lh-one'} aria-label="장면과 촬영지 기록">
      <div className="lh-collage-caption lh-caption-top">
        <span>FIELD FILE / {two(main.placeId % 100)}</span>
        <span>{area(main.address)}</span>
      </div>
      <Link className="lh-main-frame" to={`/places/${main.placeId}`} aria-label={`${main.name}, 촬영지 기록 보기`}>
        <span className="lh-frame-corner lh-corner-tl" />
        <span className="lh-frame-corner lh-corner-tr" />
        <span className="lh-frame-corner lh-corner-bl" />
        <span className="lh-frame-corner lh-corner-br" />
        <span className="lh-frame-edge">R/T &nbsp;·&nbsp; ORIGINAL FRAME</span>
        <span className="lh-frame-word" aria-hidden="true">
          {work.year ?? work.title}
        </span>
        <span className="lh-main-caption">
          <small>LOCATION FILE</small>
          <strong>{main.name}</strong>
          <span>
            {area(main.address)} &nbsp;/&nbsp; {work.title}
          </span>
        </span>
      </Link>
      <svg className="lh-return-line" viewBox="0 0 430 300" fill="none" aria-hidden="true">
        <path
          d="M410 36C333 56 342 144 261 153C208 159 192 101 130 117C75 131 82 216 19 250"
          stroke="currentColor"
          strokeWidth="2"
          strokeDasharray="5 7"
        />
        <path d="m30 237-12 15 18 2" stroke="currentColor" strokeWidth="2" strokeLinecap="square" strokeLinejoin="miter" />
        <circle cx="261" cy="153" r="5" fill="currentColor" />
      </svg>
      {inset && (
        <Link className="lh-inset-frame" to={`/places/${inset.placeId}`} aria-label={`${inset.name}, 지금의 장소 보기`}>
          <span className="lh-inset-chip">
            THEN <b>↙</b> NOW
          </span>
          <span className="lh-inset-meta">
            <small>SCENE FOUND</small>
            <strong>{inset.name}</strong>
            <span>{area(inset.address)}</span>
          </span>
        </Link>
      )}
      <div className="lh-collage-index">
        <b>01</b>
        <span>
          기억에서 그 자리로
          <br />
          장면을 따라 걷습니다
        </span>
      </div>
    </div>
  );
}

function Works({ works }: { works: WorkItem[] }) {
  return (
    <section className="lh-works-section wrap">
      <div className="lh-section-head">
        <div>
          <p className="lh-kicker">01 &nbsp;/&nbsp; SCREEN ARCHIVE</p>
          <h2>
            한 장면이
            <br />
            여행의 시작이 되도록.
          </h2>
        </div>
        <div className="lh-section-aside">
          <p>
            작품 속에 오래 머물렀던 순간을 골라보세요.
            <br />그 장면을 찍은 곳을 찾아드려요.
          </p>
          <Link to="/works">
            작품 모두 보기 <span>↗</span>
          </Link>
        </div>
      </div>
      <div className={`lh-work-grid lh-n${works.length}`}>
        {works.map((w, i) => (
          <Link
            key={w.id}
            className={`lh-work-card lh-work-${i + 1}`}
            to={`/works/${w.id}`}
            aria-label={`${w.title}${w.year ? ` ${w.year}년` : ''} 작품 보기`}
          >
            <span className="lh-work-number">FRAME&nbsp; {two(i + 1)}</span>
            <span className="lh-work-open" aria-hidden="true">
              ↗
            </span>
            <span className="lh-work-year" aria-hidden="true">
              {w.year ?? '?'}
            </span>
            <span className="lh-work-info">
              <small>
                {w.type}
                {w.year && <> &nbsp;·&nbsp; {w.year}</>}
              </small>
              <strong>{w.title}</strong>
              <span>촬영지 {w.placeCount}곳</span>
            </span>
          </Link>
        ))}
      </div>
    </section>
  );
}

function Location({ place, work }: { place: PlaceItem; work: WorkItem }) {
  return (
    <section className="lh-location-section">
      <div className="lh-location-inner wrap">
        <div className="lh-location-heading">
          <p className="lh-kicker">02 &nbsp;/&nbsp; THEN, NOW, HERE</p>
          <h2>
            장면이 남아 있는
            <br />
            <em>오늘의 그 자리.</em>
          </h2>
          <p>
            화면 속 풍경과 오늘의 현장을 나란히 놓고
            <br />
            다시 찾아갈 수 있도록 기록합니다.
          </p>
          <Link className="lh-text-link" to="/map">
            지도에서 촬영지 찾기 <span>↗</span>
          </Link>
        </div>
        <div className="lh-location-feature">
          <Link className="lh-location-image" to={`/places/${place.placeId}`} aria-label={`${place.name} 장소 정보 보기`}>
            <span className="lh-location-image-label">
              THEN <b>↙</b> NOW
            </span>
            <span className="lh-frame-word" aria-hidden="true">
              {place.name}
            </span>
          </Link>
          <div className="lh-location-data">
            <div>
              <small>SCENE LOCATION</small>
              <h3>{place.name}</h3>
              <p>
                {area(place.address)} &nbsp;·&nbsp; {work.title}
              </p>
            </div>
            <Link to={`/places/${place.placeId}`} aria-label={`${place.name} 촬영지 상세 보기`}>
              ↗
            </Link>
          </div>
        </div>
        <div className="lh-location-note">
          <span className="lh-note-mark">↙</span>
          <p>
            사진 속 장면을 따라, 실제 그 자리까지.
            <br />
            <strong>시간이 지나도 남아 있는 풍경을 발견해 보세요.</strong>
          </p>
        </div>
      </div>
    </section>
  );
}

// 지역과 "방문 가능한 곳만"으로 고른다. 조건은 이 화면에만 두고, 지도로 가면 같은 조건을 주소에 넘긴다
function PlaceIndex() {
  const [region, setRegion] = useState('');
  const [open, setOpen] = useState(false);
  const [list, setList] = useState<{ key: string; list: PlaceList }>();
  const [failed, setFailed] = useState(false);
  const filter = { q: '', region, state: open ? 'OPEN' : '', work: '' };
  const key = pageQuery(filter);

  useEffect(() => {
    let old = false;
    setFailed(false);
    api<PlaceList>(`/api/places${key ? `?${key}` : ''}`)
      .then((got) => !old && setList({ key, list: got }))
      .catch(() => !old && setFailed(true));
    return () => {
      old = true;
    };
  }, [key]);

  const now = list?.key === key ? list.list : undefined;
  // 처음 받기 전이나 받지 못했으면 칸을 통째로 숨긴다. 빈 칸을 보여주지 않는다
  if (!list && failed) return null;
  const regions = list?.list.regions ?? [];
  const items = now?.items ?? [];

  return (
    <section className="lh-places-section wrap">
      <div className="lh-section-head lh-places-head">
        <div>
          <p className="lh-kicker">03 &nbsp;/&nbsp; FIELD INDEX</p>
          <h2>
            가까운 장면부터
            <br />
            찾아볼까요?
          </h2>
        </div>
        <Link className="lh-map-link" to={`/map${key ? `?${key}` : ''}`}>
          <span>{region ? `${region} 촬영지 지도` : '전국 촬영지 지도'}</span>
          <b>↗</b>
        </Link>
      </div>
      <div className="lh-filter-row">
        <div className="lh-filters" role="group" aria-label="지역 고르기">
          {['', ...regions].map((r) => (
            <button
              key={r || 'all'}
              className={r === region ? 'lh-filter is-active' : 'lh-filter'}
              aria-pressed={r === region}
              onClick={() => setRegion(r)}
            >
              {r || '전체'}
            </button>
          ))}
        </div>
        <button className={open ? 'lh-visited is-active' : 'lh-visited'} aria-pressed={open} onClick={() => setOpen(!open)}>
          <span className="lh-check" aria-hidden="true">
            ✓
          </span>{' '}
          방문 가능한 곳만
        </button>
      </div>
      {now && items.length === 0 ? (
        <div className="lh-no-results">
          <p>{open ? '방문할 수 있다고 확인된 곳이 아직 없어요.' : '아직 이 지역에 기록된 장면이 없어요.'}</p>
          <button
            onClick={() => {
              setOpen(false);
              setRegion('');
            }}
          >
            모든 촬영지 보기
          </button>
        </div>
      ) : (
        <div className="lh-place-grid" aria-busy={!now}>
          {items.slice(0, PLACES).map((p, i) => (
            <Link key={p.placeId} className="lh-place-card" to={`/places/${p.placeId}`}>
              <span className="lh-place-image">
                <small>{two(i + 1)} / LOCATION</small>
                <b aria-hidden="true">↗</b>
                <span className="lh-frame-word" aria-hidden="true">
                  {p.name}
                </span>
              </span>
              <span className="lh-place-info">
                <strong>{p.name}</strong>
                {area(p.address) && <span>{area(p.address)}</span>}
                <small>
                  {p.works[0] && <>{p.works[0].title} &nbsp;·&nbsp; </>}
                  {stateText(p)}
                </small>
              </span>
            </Link>
          ))}
        </div>
      )}
      {now && items.length > PLACES && (
        <Link className="btn sec2 lh-more" to={`/map${key ? `?${key}` : ''}`}>
          {items.length - PLACES}곳 더 지도에서 보기
        </Link>
      )}
    </section>
  );
}
