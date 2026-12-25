import { NavLink, Outlet } from 'react-router';
import { useMember } from '../auth';

const TABS = [
  { to: '/records', text: '다녀온 곳' },
  { to: '/records/saved', text: '저장한 곳' },
  { to: '/records/trips', text: '여행 일정' },
];

// 내 기록의 틀. 탭마다 주소와 화면이 따로 있다
export default function Records() {
  if (!useMember()) return null;
  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>내 기록 | Re:There</title>
      <meta name="robots" content="noindex" />
      <h1 className="h1">내 기록</h1>
      <nav className="tabs" aria-label="내 기록">
        {TABS.map((t) => (
          <NavLink key={t.to} to={t.to} end aria-current="true" style={{ display: 'flex', alignItems: 'center', textDecoration: 'none' }}>
            {t.text}
          </NavLink>
        ))}
      </nav>
      <Outlet />
    </section>
  );
}

export function NotReady() {
  return (
    <p className="sub" style={{ paddingTop: '32px' }}>
      아직 준비하고 있는 화면이에요.
    </p>
  );
}
