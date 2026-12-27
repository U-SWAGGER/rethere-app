import { useState } from 'react';
import { Link, NavLink, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../auth';
import { useNotifications } from '../notifications';
import BackMark from './BackMark';

// 머리말
export default function Header() {
  const [menu, setMenu] = useState(false);
  const close = () => setMenu(false);
  const navigate = useNavigate();
  // 첫 화면과 찾기 화면에는 본문에 찾기 칸이 있어서 머리말에서는 뺀다
  const { pathname } = useLocation();
  const showSearch = pathname !== '/' && pathname !== '/search';
  const { me, openLogin, logout } = useAuth();
  const unread = useNotifications().list?.filter((n) => !n.read).length ?? 0;
  const login = () => {
    close();
    openLogin();
  };
  // 가입을 끝내지 않은 사람은 이름이 없다
  const my = me && (me.joined ? { to: '/me', text: me.nickname } : { to: '/join', text: '가입 마치기' });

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
          {me?.admin && <NavLink to="/admin/places">운영</NavLink>}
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
          {me?.joined && (
            <Link
              to="/notifications"
              className="ib bel"
              onClick={close}
              aria-label={unread ? `알림, 새 소식 ${unread}개` : '알림'}
            >
              <svg
                width="21"
                height="21"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.8"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M6 16.500V10.800a6 6 0 0 1 12 0v5.700l1.500 1.800h-15ZM10 20.800h4" />
              </svg>
              {unread > 0 && <i />}
            </Link>
          )}
          {me === null && (
            <button type="button" className="btn sec2 lgn" style={{ fontSize: '15px' }} onClick={login}>
              로그인
            </button>
          )}
          {my && (
            <Link to={my.to} className="btn sec2 lgn" style={{ fontSize: '15px' }}>
              {my.text}
              <svg
                className="pl-chev"
                width="15"
                height="15"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.8"
                aria-hidden="true"
              >
                <path d="m5 9 7 7 7-7" />
              </svg>
            </Link>
          )}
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
          {me === null && (
            <button type="button" className="btn pri" style={{ width: '100%', marginTop: '18px' }} onClick={login}>
              로그인
            </button>
          )}
          {me?.admin && (
            <NavLink to="/admin/places" onClick={close}>
              운영
            </NavLink>
          )}
          {my && (
            <>
              <NavLink to={my.to} onClick={close}>
                {me.joined ? '내 정보' : my.text}
              </NavLink>
              {me.joined && (
                <NavLink to="/friends" onClick={close}>
                  친구
                </NavLink>
              )}
              <button
                type="button"
                className="btn sec2"
                style={{ width: '100%', marginTop: '18px' }}
                onClick={() =>
                  logout().then(() => {
                    close();
                    navigate('/');
                  })
                }
              >
                로그아웃
              </button>
            </>
          )}
        </nav>
      )}
    </header>
  );
}
