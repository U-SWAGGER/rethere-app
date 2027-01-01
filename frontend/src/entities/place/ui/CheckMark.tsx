import { useState } from 'react';
import type { ReactNode } from 'react';
import type { Check } from '@/shared/api';
import { CHECKS } from '../lib/checks';
import styles from './CheckMark.module.css';

// 색을 못 봐도 구분되게 모양을 다르게 한다: 채운 원과 체크, 빈 원과 체크, 점선 원과 물음표
const SHAPE: Record<Check, ReactNode> = {
  OFFICIAL: (
    <>
      <circle cx="12" cy="12" r="10" fill="currentColor" />
      <path d="m7.5 12.3 3 3 6-6.3" className={styles.cut} />
    </>
  ),
  UNOFFICIAL: (
    <>
      <circle cx="12" cy="12" r="9.5" stroke="currentColor" />
      <path d="m7.5 12.3 3 3 6-6.3" stroke="currentColor" />
    </>
  ),
  UNVERIFIED: (
    <>
      <circle cx="12" cy="12" r="9.5" stroke="currentColor" strokeDasharray="3 3.6" />
      <path d="M9.4 9.6a2.6 2.6 0 1 1 3.7 2.4c-.8.4-1.1.8-1.1 1.6M12 16.6v.1" stroke="currentColor" />
    </>
  ),
};

// 확인 아이콘. 누르면 뜻을 알려주고, 마우스는 올려도 나온다
export function CheckMark({ check }: { check: Check }) {
  const [open, setOpen] = useState(false);
  const [over, setOver] = useState(false);
  const { name, text } = CHECKS[check];
  const close = () => {
    setOpen(false);
    setOver(false);
  };
  return (
    <span
      className={styles.mark}
      data-open={open || over}
      // 터치도 올린 것으로 알려서 마우스만 본다
      onPointerEnter={(e) => e.pointerType === 'mouse' && setOver(true)}
      onPointerLeave={() => setOver(false)}
      onKeyDown={(e) => e.key === 'Escape' && close()}
    >
      <button
        type="button"
        data-check={check}
        onClick={() => (open ? close() : setOpen(true))}
        aria-expanded={open || over}
        aria-label={`확인 표시: ${name}`}
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          {SHAPE[check]}
        </svg>
      </button>
      <span role="status">{(open || over) && text}</span>
    </span>
  );
}
