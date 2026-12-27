import { useEffect, useRef } from 'react';
import type { Access, ClosedDays, Warning } from '../api';
import { closedDaysText } from '../closedDays';
import { monthDay, weekday } from '../dates';

type Props = {
  name: string;
  warnings: Warning[];
  date: string | null;
  closedDays: ClosedDays | null;
  access: Access;
  onGo: () => void;
  onClose: () => void;
};

// 쉬는 날이나 사유지, 통제 중인 곳을 일정에 넣기 전에 묻는 창. 사유지와 통제의 글은 디자인에 없어서 지었다 [제안]
export default function VisitWarning({ name, warnings, date, closedDays, access, onGo, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  const first = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
    first.current?.focus();
  }, []);
  const close = () => ref.current?.close();
  const closed = warnings.includes('CLOSED');
  const title = closed ? '그날은 쉬는 날이에요' : access === '통제' ? '지금은 통제 중이에요' : '사유지예요';

  return (
    <dialog ref={ref} className="dlg" role="alertdialog" aria-label={title} onClose={onClose}>
      <h2 className="h2" style={{ fontSize: '23px', marginBottom: '14px' }}>
        {title}
      </h2>
      <p style={{ fontWeight: '700', overflowWrap: 'anywhere' }}>{name}</p>
      {closed && date && closedDays && (
        <>
          <p>
            고른 날은 {monthDay(date)} {weekday(date)}이에요.
            <br />
            쉬는 날: {closedDaysText(closedDays)}
          </p>
          <p className="cap" style={{ marginTop: '6px' }}>
            쉬는 날은 바뀔 수 있으니 가기 전에 한 번 더 확인해 주세요.
          </p>
        </>
      )}
      {warnings.includes('RESTRICTED') && (
        <p style={{ marginTop: closed ? '12px' : '0' }}>
          {access === '통제'
            ? '지금은 통제 중이라 들어가지 못할 수 있어요. 가기 전에 확인해 주세요.'
            : '사유지라 들어가지 못할 수 있어요. 허락 없이 들어가지 말아 주세요.'}
        </p>
      )}
      <div style={{ marginTop: '20px', display: 'flex', gap: '8px' }}>
        <button ref={first} type="button" className="btn pri" style={{ flex: '1' }} onClick={close}>
          {closed ? '다른 날 고르기' : '넣지 않기'}
        </button>
        <button
          type="button"
          className="btn sec2"
          style={{ flex: '1' }}
          onClick={() => {
            close();
            onGo();
          }}
        >
          그래도 넣기
        </button>
      </div>
    </dialog>
  );
}
