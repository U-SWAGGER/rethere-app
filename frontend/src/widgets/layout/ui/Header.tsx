import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { useAuth } from '@/entities/user';
import { useNotifications } from '@/features/notifications';
import { Icon } from '@/shared/ui';
import { menuOf } from '../lib/navigation';
import type { Menu } from '../lib/navigation';
import styles from './Header.module.css';
import Logo from './Logo';

const MENU: [Menu, string, string][] = [
  ['works', '/works', '작품'],
  ['map', '/map', '지도'],
  ['saved', '/records/saved', '저장'],
  ['trips', '/records/trips', '내 여행'],
  ['records', '/records', '내 기록'],
];
const ADMIN: [Menu, string, string] = ['admin', '/admin', '운영'];

// 머리말. 700px 이하에서는 메뉴를 단추 안에 넣는다
export default function Header() {
  const [open, setOpen] = useState(false);
  const close = () => setOpen(false);
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const { me, openLogin, logout } = useAuth();
  const unread = useNotifications().list?.filter((n) => !n.read).length ?? 0;
  const on = menuOf(pathname);

  // 하단 탭처럼 메뉴 밖에서 화면을 옮겨도 닫는다
  useEffect(close, [pathname]);

  const links = (me?.admin ? [...MENU, ADMIN] : MENU).map(([menu, to, text]) => (
    <Link key={menu} to={to} onClick={close} aria-current={menu !== on ? undefined : pathname === to ? 'page' : 'true'}>
      {text}
    </Link>
  ));
  const login = () => {
    close();
    openLogin();
  };

  return (
    <header className={styles.header}>
      <div className={styles.bar}>
        <Link to="/" className={styles.logo} onClick={close} aria-label="Re:There 다시 그곳에. 첫 화면">
          <Logo />
        </Link>
        <i className={styles.line} aria-hidden="true" />
        <nav className={styles.menu} aria-label="주 메뉴">
          {links}
        </nav>
        <i className={styles.line} aria-hidden="true" />
        <div className={styles.tools}>
          <Link to="/search" className={styles.round} onClick={close} aria-label="작품이나 장소 찾기">
            <Icon name="search" size={20} />
          </Link>
          {me?.joined && (
            <>
              <Link
                to="/notifications"
                className={styles.round}
                onClick={close}
                aria-label={unread ? `알림, 새 소식 ${unread}개` : '알림'}
              >
                <Icon name="bell" size={20} />
                {unread > 0 && <i className={styles.dot} />}
              </Link>
              <Link
                to="/me"
                className={`${styles.round} ${styles.wide}`}
                aria-label={`${me.nickname}, 내 정보`}
                title={me.nickname ?? undefined}
              >
                <span className={styles.face}>{[...(me.nickname ?? '')][0]}</span>
              </Link>
            </>
          )}
          {me === null && (
            <button type="button" className={`${styles.text} ${styles.wide}`} onClick={login}>
              로그인
            </button>
          )}
          {me && !me.joined && (
            <Link to="/join" className={`${styles.text} ${styles.wide}`}>
              가입 마치기
            </Link>
          )}
          <button
            type="button"
            className={`${styles.round} ${styles.narrow}`}
            onClick={() => setOpen(!open)}
            aria-expanded={open}
            aria-label={open ? '메뉴 닫기' : '메뉴 열기'}
          >
            <Icon name={open ? 'x' : 'menu'} size={22} />
          </button>
        </div>
      </div>
      {open && (
        <nav className={`${styles.sheet} ${styles.narrow}`} aria-label="메뉴">
          {links}
          {me?.joined && (
            <>
              <Link to="/me" onClick={close}>
                내 정보
              </Link>
              <Link to="/friends" onClick={close}>
                친구
              </Link>
            </>
          )}
          {me && !me.joined && (
            <Link to="/join" onClick={close}>
              가입 마치기
            </Link>
          )}
          {me === null && (
            <button type="button" className={styles.login} onClick={login}>
              로그인
            </button>
          )}
          {me && (
            <button
              type="button"
              className={styles.logout}
              onClick={() =>
                logout().then(() => {
                  close();
                  navigate('/');
                })
              }
            >
              로그아웃
            </button>
          )}
        </nav>
      )}
    </header>
  );
}
