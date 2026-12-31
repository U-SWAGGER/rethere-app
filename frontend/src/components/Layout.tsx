import { Outlet, ScrollRestoration } from 'react-router';
import { AuthProvider } from '../auth';
import { NotificationProvider } from '../notifications';
import Footer from './Footer';
import Header from './Header';
import VisitCounter from './VisitCounter';

// 모든 화면을 감싸는 틀. app/styles/legacy.css의 규칙은 .rs 안에서만 걸린다
export default function Layout() {
  return (
    <div className="rs">
      <AuthProvider>
        <NotificationProvider>
          <VisitCounter />
          <Header />
          <main>
            <Outlet />
          </main>
          <Footer />
        </NotificationProvider>
      </AuthProvider>
      <ScrollRestoration />
    </div>
  );
}
