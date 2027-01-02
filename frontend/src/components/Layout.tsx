import { Outlet, ScrollRestoration } from 'react-router';
import { AuthProvider } from '../auth';
import { NotificationProvider } from '@/features/notifications';
import { Footer, Header, TabBar } from '@/widgets/layout';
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
          <TabBar />
        </NotificationProvider>
      </AuthProvider>
      <ScrollRestoration />
    </div>
  );
}
