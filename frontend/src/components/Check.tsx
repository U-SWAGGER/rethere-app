// role="checkbox"인 단추 안의 네모
export default function Check({ on }: { on: boolean }) {
  return (
    <span className="ck" data-on={on}>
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
        <path d="M6 12.500l4 4 8-9" />
      </svg>
    </span>
  );
}
