import { useEffect, useId } from 'react';
import type { ReactNode, RefObject } from 'react';
import styles from './Dialog.module.css';
import { Icon } from './Icon';

type Props = {
  /** 닫을 때는 ref.current?.close()를 부른다. 그래야 키보드의 위치가 누른 단추로 돌아간다 */
  ref: RefObject<HTMLDialogElement | null>;
  title: string;
  /** 제목 아래의 작은 글 */
  sub?: string;
  /** 닫힌 뒤에 부른다. 여기서 창을 그리지 않게 한다 */
  onClose: () => void;
  /** 하던 일을 멈추고 묻는 창이면 참이다. 닫기 단추 대신 고를 단추를 children에 둔다 */
  ask?: boolean;
  /** 표가 있는 긴 글처럼 넓어야 읽기 좋을 때 */
  wide?: boolean;
  children: ReactNode;
};

// 화면 위에 뜨는 창. 그리면 바로 열린다
export function Dialog({ ref, title, sub, onClose, ask, wide, children }: Props) {
  const id = useId();
  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  return (
    <dialog
      ref={ref}
      className={wide ? `${styles.dialog} ${styles.wide}` : styles.dialog}
      role={ask ? 'alertdialog' : undefined}
      aria-labelledby={id}
      aria-describedby={sub ? `${id}-sub` : undefined}
      onClose={onClose}
    >
      <div className={styles.head}>
        <div>
          <h2 id={id}>{title}</h2>
          {sub && <p id={`${id}-sub`}>{sub}</p>}
        </div>
        {!ask && (
          <button type="button" className={styles.close} aria-label="닫기" onClick={() => ref.current?.close()}>
            <Icon name="x" size={22} />
          </button>
        )}
      </div>
      {children}
    </dialog>
  );
}
