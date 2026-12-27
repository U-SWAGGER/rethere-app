import { useEffect, useRef } from 'react';

type Props = { title: string; text: string; yes: string; no?: string; onYes: () => void; onClose: () => void };

// 운영 화면에서 한 번 더 묻는 창. 그대로 두는 쪽이 먼저 눌리게 앞에 둔다
export default function AskDialog({ title, text, yes, no = '그대로 두기', onYes, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  return (
    <dialog ref={ref} className="dlg" role="alertdialog" aria-labelledby="ask-title" aria-describedby="ask-text" onClose={onClose}>
      <h2 id="ask-title" className="h2" style={{ marginBottom: '14px', fontSize: '23px' }}>
        {title}
      </h2>
      <p id="ask-text" className="sub">
        {text}
      </p>
      <div style={{ marginTop: '20px', display: 'flex', gap: '8px' }}>
        <button type="button" className="btn pri" style={{ flex: '1' }} onClick={() => ref.current?.close()}>
          {no}
        </button>
        <button type="button" className="btn sec2" style={{ flex: '1' }} onClick={onYes}>
          {yes}
        </button>
      </div>
    </dialog>
  );
}
