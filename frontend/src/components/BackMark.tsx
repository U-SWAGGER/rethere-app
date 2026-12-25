// 로고 옆의 돌아오는 화살표. 머리말과 꼬리말이 함께 쓴다
export default function BackMark() {
  return (
    <svg
      className="pl-back"
      width="30"
      height="30"
      viewBox="0 0 32 32"
      fill="none"
      stroke="currentColor"
      strokeWidth="3.2"
      aria-hidden="true"
    >
      <path d="M12 5 4 13l8 8M5 13h14c6 0 9 4 9 11" />
    </svg>
  );
}
