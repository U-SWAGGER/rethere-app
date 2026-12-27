import { useEffect, useRef } from 'react';

type Props = { title: string; text: string; action: string; onConfirm: () => void; onClose: () => void };

// 되돌리기 어려운 일을 하기 전에 묻는 창
export default function ConfirmDialog({ title, text, action, onConfirm, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  const keep = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
    // 잘못 누르지 않게 처음 초점을 "그대로 두기"에 둔다. autoFocus는 <dialog>가 열릴 때 듣지 않는다
    keep.current?.focus();
  }, []);
  const close = () => ref.current?.close();

  return (
    <dialog ref={ref} className="dlg" role="alertdialog" aria-label={title} onClose={onClose}>
      <h2 className="h2" style={{ fontSize: '23px', marginBottom: '14px', overflowWrap: 'anywhere' }}>
        {title}
      </h2>
      <p className="sub">{text}</p>
      <div style={{ marginTop: '20px', display: 'flex', gap: '8px' }}>
        <button
          type="button"
          className="btn pri"
          style={{ flex: '1' }}
          onClick={() => {
            close();
            onConfirm();
          }}
        >
          {action}
        </button>
        <button ref={keep} type="button" className="btn sec2" style={{ flex: '1' }} onClick={close}>
          그대로 두기
        </button>
      </div>
    </dialog>
  );
}
