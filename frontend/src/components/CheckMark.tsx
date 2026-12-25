import { useState } from 'react';

// 공식 자료로 확인된 촬영지에만 붙인다. 글자 없이 아이콘만 두고, 누르면 뜻을 알려준다
export default function CheckMark() {
  const [open, setOpen] = useState(false);
  return (
    <span className="ckm">
      <button type="button" onClick={() => setOpen(!open)} aria-expanded={open} aria-label="확인 아이콘의 뜻">
        <svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true">
          <circle cx="12" cy="12" r="10" fill="currentColor" />
          <path d="m7.500 12.300 3 3 6-6.300" fill="none" stroke="#fff" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </button>
      <span role="status">{open && '제작사·지자체 발표로 확인된 촬영지'}</span>
    </span>
  );
}
