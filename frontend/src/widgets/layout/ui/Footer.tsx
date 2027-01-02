import { Link, useLocation } from 'react-router';
import styles from './Footer.module.css';
import Logo from './Logo';

// 꼬리말. 지도 화면에는 없다
export default function Footer() {
  const { pathname } = useLocation();
  if (pathname === '/map') return null;
  return (
    <footer className={styles.footer}>
      <div className={styles.inner}>
        <div className={styles.top}>
          <Logo />
          <nav aria-label="안내">
            <Link to="/rule">확인 기준</Link>
            <Link to="/terms">이용약관</Link>
            <Link to="/privacy">
              <strong>개인정보 처리방침</strong>
            </Link>
            <Link to="/help">고객센터</Link>
          </nav>
        </div>
        <p>
          촬영지 자료: 한국문화정보원 미디어콘텐츠 영상 촬영지 데이터(2022), 일부 위치{' '}
          <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">
            © OpenStreetMap contributors
          </a>
        </p>
      </div>
    </footer>
  );
}
