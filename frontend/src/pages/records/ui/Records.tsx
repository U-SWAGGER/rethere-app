import { NavLink, Outlet } from 'react-router';
import { useMember } from '@/entities/user';
import styles from './Records.module.css';

const TABS = [
  { to: '/records', text: '다녀온 곳' },
  { to: '/records/saved', text: '저장한 곳' },
  { to: '/records/trips', text: '여행 일정' },
];

// 내 기록의 틀. 탭마다 주소와 화면이 따로 있다. 화면은 라우터가 넣는다
export function Records() {
  if (!useMember()) return null;
  return (
    <div className={styles.page}>
      <title>내 기록 | Re:There</title>
      <meta name="robots" content="noindex" />
      <h1>내 기록</h1>
      <nav className={styles.tabs} aria-label="내 기록">
        {TABS.map((t) => (
          <NavLink key={t.to} to={t.to} end>
            {t.text}
          </NavLink>
        ))}
      </nav>
      <Outlet />
    </div>
  );
}
