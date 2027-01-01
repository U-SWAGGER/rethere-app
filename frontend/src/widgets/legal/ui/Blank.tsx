import type { ReactNode } from 'react';
import styles from './Legal.module.css';

// 약관과 처리방침에서 팀이 아직 정하지 않은 곳. 실제 사용자를 받기 전에 하나도 남지 않아야 한다 (#197)
export default function Blank({ children }: { children: ReactNode }) {
  return <mark className={styles.blank}>[정하는 중: {children}]</mark>;
}
