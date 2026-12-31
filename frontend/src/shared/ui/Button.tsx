import type { ComponentProps } from 'react';
import styles from './Button.module.css';

type Props = ComponentProps<'button'> & { look?: 'ink' | 'line' };

// 글자가 있는 단추. ink는 화면에서 가장 중요한 하나에만 쓴다. 다른 주소로 가는 것은 단추가 아니라 Link로 만든다
export function Button({ look = 'line', className = '', ...rest }: Props) {
  return <button type="button" {...rest} className={`${styles.button} ${styles[look]} ${className}`} />;
}
