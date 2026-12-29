import { useEffect, useRef } from 'react';
import type { MouseEvent, ReactNode } from 'react';

// 가입하다가 약관을 읽는 창. 적던 이름과 체크가 그대로 남는다
export default function LegalDialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  // 글 안의 링크를 누르면 가입 화면을 떠나므로 새 탭으로 연다
  const openOutside = (e: MouseEvent) => {
    const link = (e.target as Element).closest('a');
    if (!link || link.protocol === 'mailto:') return;
    e.preventDefault();
    window.open(link.href, '_blank', 'noopener');
  };

  return (
    <dialog ref={ref} className="dlg legal-dlg" aria-labelledby="legal-title" onClose={onClose}>
      <div style={{ marginBottom: '14px', display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
        <h2 id="legal-title" className="h2" style={{ fontSize: '23px' }}>
          {title}
        </h2>
        <button
          type="button"
          className="ib"
          style={{ flex: 'none', margin: '-6px -8px 0 0' }}
          aria-label="닫기"
          onClick={() => ref.current?.close()}
        >
          <svg
            width="22"
            height="22"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
          >
            <path d="M6 6l12 12M18 6 6 18" />
          </svg>
        </button>
      </div>
      <div className="wk rule legal" tabIndex={0} role="region" aria-labelledby="legal-title" onClickCapture={openOutside}>
        {children}
      </div>
    </dialog>
  );
}
