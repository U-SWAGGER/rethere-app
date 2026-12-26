import { Link } from 'react-router';

// 작품과 장소 화면 위의 "작품 > 지금 화면"
export default function Crumb({ here }: { here?: string }) {
  return (
    <nav className="crumb" aria-label="지금 위치">
      <Link to="/works">작품</Link>
      {here && (
        <>
          <span aria-hidden="true">&gt;</span>
          <span>{here}</span>
        </>
      )}
    </nav>
  );
}
