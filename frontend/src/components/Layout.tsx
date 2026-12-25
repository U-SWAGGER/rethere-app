import { Outlet, ScrollRestoration } from 'react-router';
import { AuthProvider } from '../auth';
import Footer from './Footer';
import Header from './Header';

// 모든 화면을 감싸는 틀. site.css의 규칙은 .rs 안에서만 걸린다
export default function Layout() {
  return (
    <div className="rs">
      <AuthProvider>
        <Header />
        <main>
          <Outlet />
        </main>
        <Footer />
      </AuthProvider>
      <ScrollRestoration />
    </div>
  );
}
