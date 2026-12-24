import { Link } from 'react-router';

// 꼬리말
export default function Footer() {
  return (
    <footer className="ftr">
      <div className="wrap">
        <div className="in">
          <span className="logo">Re:There</span>
          <span className="cap">© 2026 Re:There</span>
          <nav aria-label="안내">
            <Link to="/rule">확인 기준</Link>
            <Link to="/terms">이용약관</Link>
            <Link to="/privacy">개인정보처리방침</Link>
            <Link to="/help">고객센터</Link>
          </nav>
        </div>
        <p className="cap">촬영지 자료: 한국문화정보원 미디어콘텐츠 영상 촬영지 데이터(2022)</p>
      </div>
    </footer>
  );
}
