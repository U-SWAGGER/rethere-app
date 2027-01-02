import { useEffect, useRef } from 'react';
import { Button } from './Button';
import styles from './ConfirmDialog.module.css';
import { Dialog } from './Dialog';

type Props = { title: string; text: string; action: string; onConfirm: () => void; onClose: () => void };

// 되돌리기 어려운 일을 하기 전에 묻는 창
export function ConfirmDialog({ title, text, action, onConfirm, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  const keep = useRef<HTMLButtonElement>(null);
  // 잘못 누르지 않게 처음 초점을 "그대로 두기"에 둔다. autoFocus는 <dialog>가 열릴 때 듣지 않는다
  useEffect(() => keep.current?.focus(), []);
  const close = () => ref.current?.close();

  return (
    <Dialog ref={ref} ask title={title} sub={text} onClose={onClose}>
      <div className={styles.choices}>
        <Button
          look="ink"
          onClick={() => {
            close();
            onConfirm();
          }}
        >
          {action}
        </Button>
        <Button ref={keep} onClick={close}>
          그대로 두기
        </Button>
      </div>
    </Dialog>
  );
}
