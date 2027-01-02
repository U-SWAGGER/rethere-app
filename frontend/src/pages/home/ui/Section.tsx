import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { Icon } from '@/shared/ui';
import styles from './Section.module.css';

type Props = { title: string; lead?: ReactNode; to?: string; more?: string; children: ReactNode };

// 제목이 있는 칸. to가 있으면 더 보는 링크를 둔다
export default function Section({ title, lead, to, more, children }: Props) {
  return (
    <section className={styles.section}>
      <div className={styles.head}>
        <h2>{title}</h2>
        {to && (
          <Link to={to}>
            {more}
            <Icon name="chevron-right" size={18} />
          </Link>
        )}
      </div>
      {lead && <p className={styles.lead}>{lead}</p>}
      {children}
    </section>
  );
}
