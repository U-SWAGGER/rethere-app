import { Link } from 'react-router';
import { Icon } from '@/shared/ui';
import { filterQuery, pageNumbers } from '../model/workFilter';
import type { Filter } from '../model/workFilter';
import styles from './Pager.module.css';

// 쪽 번호. 주소로 옮겨 가므로 뒤로 가기와 새 탭으로 열기가 된다
export default function Pager({ filter, pages }: { filter: Filter; pages: number }) {
  const to = (page: number) => `?${filterQuery({ ...filter, page })}`;
  const { page } = filter;
  return (
    <nav className={styles.pager} aria-label="쪽 이동">
      {page > 1 && (
        <Link to={to(page - 1)} aria-label="앞쪽">
          <Icon name="chevron-left" size={20} />
        </Link>
      )}
      {pageNumbers(page, pages).map((n, i) =>
        n === null ? (
          <span key={`gap${i}`} aria-hidden="true">
            …
          </span>
        ) : (
          <Link key={n} to={to(n)} aria-label={`${n}쪽`} aria-current={n === page ? 'page' : undefined}>
            {n}
          </Link>
        ),
      )}
      {page < pages && (
        <Link to={to(page + 1)} aria-label="뒤쪽">
          <Icon name="chevron-right" size={20} />
        </Link>
      )}
    </nav>
  );
}
