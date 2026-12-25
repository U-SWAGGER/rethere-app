import { useState } from 'react';
import { Link, NavLink, useLocation, useNavigate } from 'react-router';
import BackMark from './BackMark';

// 머리말. 로그인한 뒤의 모양(알림, 내 정보)과 운영 화면의 머리말은 로그인을 만들 때 옮긴다
export default function Header() {
  const [menu, setMenu] = useState(false);
  const close = () => setMenu(false);
  const navigate = useNavigate();
  // 첫 화면과 찾기 화면에는 본문에 찾기 칸이 있어서 머리말에서는 뺀다
  const { pathname } = useLocation();
  const showSearch = pathname !== '/' && pathname !== '/search';
  // 데모에서는 로그인 창이 뜨는 버튼이다. 로그인을 만들 때까지 준비 중 화면으로 보낸다
  const login = () => {
    close();
    navigate('/login');
  };

  return (
    <header className="hdr">
      <div className="wrap">
        <Link to="/" className="logo" onClick={close} aria-label="Re:There 다시 그곳에. 첫 화면">
          Re:There
          <BackMark />
          <span>다시 그곳에</span>
        </Link>
        <nav className="nav" aria-label="주 메뉴">
          <NavLink to="/works">작품</NavLink>
          <NavLink to="/map">지도</NavLink>
          <NavLink to="/records">내 기록</NavLink>
        </nav>
        <div className="hdr-r">
          {showSearch && (
            <Link to="/search" className="hs" aria-label="작품이나 장소 찾기">
              <svg
                width="19"
                height="19"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.8"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M11 18.200a7.200 7.200 0 1 0 0-14.400 7.200 7.200 0 0 0 0 14.400M16.300 16.300 20.500 20.500" />
              </svg>
              <span>작품·장소 검색</span>
            </Link>
          )}
          <button type="button" className="btn sec2 lgn" style={{ fontSize: '15px' }} onClick={login}>
            <svg
              width="18"
              height="18"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              aria-hidden="true"
            >
              <circle cx="12" cy="8" r="4" />
              <path d="M4.500 20.500c.8-4 3.700-6 7.500-6s6.700 2 7.500 6" />
            </svg>
            로그인
          </button>
          <button
            type="button"
            className="ib burger"
            onClick={() => setMenu(!menu)}
            aria-expanded={menu}
            aria-label={menu ? '메뉴 닫기' : '메뉴 열기'}
          >
            <svg
              width="24"
              height="24"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M4 7h16M4 12h16M4 17h16" />
            </svg>
          </button>
        </div>
      </div>
      {menu && (
        <nav className="mnav" aria-label="메뉴">
          <NavLink to="/map" onClick={close}>
            지도
          </NavLink>
          <NavLink to="/works" onClick={close}>
            작품
          </NavLink>
          <NavLink to="/records" onClick={close}>
            내 기록
          </NavLink>
          <NavLink to="/search" onClick={close}>
            찾기
          </NavLink>
          <NavLink to="/request" onClick={close}>
            촬영지 찾기 요청
          </NavLink>
          <button type="button" className="btn pri" style={{ width: '100%', marginTop: '18px' }} onClick={login}>
            로그인
          </button>
        </nav>
      )}
    </header>
  );
}
