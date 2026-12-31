import { Link } from 'react-router';

// 없는 화면
export default function NotFound() {
  return (
    <section className="wrap" style={{ paddingTop: '96px', paddingBottom: '40px', textAlign: 'center' }}>
      <title>찾는 화면이 없어요 | Re:There</title>
      <meta name="robots" content="noindex" />
      <h1>찾는 화면이 없어요</h1>
      <p className="sub" style={{ margin: '10px 0 28px' }}>
        주소가 바뀌었거나 지워진 화면이에요.
      </p>
      <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'center', gap: '8px' }}>
        <Link to="/" className="btn pri">
          첫 화면으로
        </Link>
        <Link to="/map" className="btn sec2">
          지도에서 찾기
        </Link>
      </div>
    </section>
  );
}
