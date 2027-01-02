import type { ReactNode } from 'react';
import styles from './Prose.module.css';

// 제목, 문단, 목록으로 된 긴 글. 안의 h2, h3, p, ul, a, strong에 모양을 입힌다. 창 안에서도 쓴다
export const Prose = ({ children }: { children: ReactNode }) => <div className={styles.prose}>{children}</div>;

/** 글만 있는 화면. 읽기 좋은 폭으로 가운데에 둔다 */
export function ProsePage({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className={styles.page}>
      <title>{`${title} | Re:There`}</title>
      <h1>{title}</h1>
      {children}
    </div>
  );
}
