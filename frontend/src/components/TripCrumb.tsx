import { Link } from 'react-router';

// 여행 화면 위의 "여행 일정 > 지금 화면"
export default function TripCrumb({ here }: { here: string }) {
  return (
    <nav className="crumb wrap" aria-label="지금 위치">
      <Link to="/records/trips">여행 일정</Link>
      <svg
        width="16"
        height="16"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        <path d="M9.500 5.500 16 12l-6.500 6.500" />
      </svg>
      <span>{here}</span>
    </nav>
  );
}
