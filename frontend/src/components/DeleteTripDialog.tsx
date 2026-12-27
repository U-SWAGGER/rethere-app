import { useEffect, useRef } from 'react';

// 여행을 지우기 전에 묻는 창
export default function DeleteTripDialog({ onDelete, onClose }: { onDelete: () => void; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const keep = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
    // 잘못 눌러 지우지 않게 처음 초점을 "그대로 두기"에 둔다. autoFocus는 <dialog>가 열릴 때 듣지 않는다
    keep.current?.focus();
  }, []);
  const close = () => ref.current?.close();

  return (
    <dialog ref={ref} className="dlg" role="alertdialog" aria-label="여행 지우기" onClose={onClose}>
      <h2 className="h2" style={{ fontSize: '23px', marginBottom: '14px' }}>
        여행을 지울까요?
      </h2>
      <p className="sub">일행 모두에게서 정산과 메모가 사라져요. 30일 안에는 되살릴 수 있어요.</p>
      <div style={{ marginTop: '20px', display: 'flex', gap: '8px' }}>
        <button
          type="button"
          className="btn pri"
          style={{ flex: '1' }}
          onClick={() => {
            close();
            onDelete();
          }}
        >
          지우기
        </button>
        <button ref={keep} type="button" className="btn sec2" style={{ flex: '1' }} onClick={close}>
          그대로 두기
        </button>
      </div>
    </dialog>
  );
}
