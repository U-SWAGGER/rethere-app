import type { ComponentProps } from 'react';
import { Link } from 'react-router';
import styles from './Button.module.css';

type Look = { look?: 'ink' | 'line' };

// 글자가 있는 단추. ink는 화면에서 가장 중요한 하나에만 쓴다. 다른 주소로 가는 것은 ButtonLink로 만든다
export function Button({ look = 'line', className = '', ...rest }: ComponentProps<'button'> & Look) {
  return <button type="button" {...rest} className={`${styles.button} ${styles[look]} ${className}`} />;
}

/** 단추처럼 보이는 링크 */
export function ButtonLink({ look = 'line', className = '', ...rest }: ComponentProps<typeof Link> & Look) {
  return <Link {...rest} className={`${styles.button} ${styles[look]} ${className}`} />;
}
