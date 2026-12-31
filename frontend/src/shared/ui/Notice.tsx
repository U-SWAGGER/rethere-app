import type { ReactNode } from 'react';
import styles from './Notice.module.css';

type Props = {
  title: string;
  children: ReactNode;
  /** 할 수 있는 일. 단추나 링크 하나 */
  action?: ReactNode;
  /** 불러오지 못했을 때처럼 바로 알려야 하면 참이다 */
  alert?: boolean;
};

// 보여줄 것이 없거나 불러오지 못했을 때의 안내
export function Notice({ title, children, action, alert }: Props) {
  return (
    <div className={styles.notice} role={alert ? 'alert' : undefined}>
      <p className={styles.title}>{title}</p>
      <p>{children}</p>
      {action}
    </div>
  );
}
