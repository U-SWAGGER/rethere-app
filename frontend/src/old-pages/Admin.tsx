import { NavLink, Outlet } from 'react-router';
import { useAuth } from '../auth';
import NotFound from './NotFound';

const TABS = [
  { to: '/admin/checks', text: '달라진 곳' },
  { to: '/admin/reports', text: '리뷰 신고' },
  { to: '/admin/fixes', text: '고치기 요청' },
  { to: '/admin/requests', text: '찾기 요청' },
  { to: '/admin/places', text: '장소 자료' },
  { to: '/admin/users', text: '계정' },
  { to: '/admin/news', text: '소식 보내기' },
  { to: '/admin/visits', text: '방문 수' },
];

// 운영 화면의 틀. 권한은 서버가 확인하고, 여기서는 관리자가 아니면 없는 화면으로 보인다
export default function Admin() {
  const { me } = useAuth();
  if (me === undefined) return null;
  if (!me?.admin) return <NotFound />;
  return (
    <section className="wrap" style={{ paddingTop: '40px' }}>
      <meta name="robots" content="noindex" />
      <h1 className="h1">확인할 일</h1>
      <nav className="tabs" aria-label="운영">
        {TABS.map((t) => (
          <NavLink key={t.to} to={t.to} aria-current="true" style={{ display: 'flex', alignItems: 'center', textDecoration: 'none' }}>
            {t.text}
          </NavLink>
        ))}
      </nav>
      <Outlet />
    </section>
  );
}
