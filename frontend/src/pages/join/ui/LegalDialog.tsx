import { useRef } from 'react';
import type { MouseEvent, ReactNode } from 'react';
import { Dialog } from '@/shared/ui';
import styles from './Join.module.css';

// 가입하다가 약관을 읽는 창. 적던 이름과 체크가 그대로 남는다. 글만 움직여서 닫기 단추가 늘 보인다
export default function LegalDialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null);

  // 글 안의 링크를 누르면 가입 화면을 떠나므로 새 탭으로 연다
  const openOutside = (e: MouseEvent) => {
    const link = (e.target as Element).closest('a');
    if (!link || link.protocol === 'mailto:') return;
    e.preventDefault();
    window.open(link.href, '_blank', 'noopener');
  };

  return (
    <Dialog ref={ref} title={title} onClose={onClose} wide>
      <div className={styles.legal} tabIndex={0} role="region" aria-label={`${title} 전문`} onClickCapture={openOutside}>
        {children}
      </div>
    </Dialog>
  );
}
