import { useRef } from 'react';
import type { Access, ClosedDays, Warning } from '@/shared/api';
import { monthDay, weekday } from '@/shared/lib';
import { Button, Dialog } from '@/shared/ui';
import { closedDaysText } from '../lib/closedDays';
import styles from './VisitWarning.module.css';

type Props = {
  name: string;
  warnings: Warning[];
  /** 담을 날. 날짜를 나중에 정하면 null이다 */
  date: string | null;
  closedDays: ClosedDays | null;
  access: Access;
  onGo: () => void;
  onClose: () => void;
};

// 쉬는 날이나 사유지, 통제 중인 곳을 일정에 넣기 전에 묻는 창
export function VisitWarning({ name, warnings, date, closedDays, access, onGo, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  const close = () => ref.current?.close();
  const closed = warnings.includes('CLOSED');

  return (
    <Dialog
      ref={ref}
      ask
      title={closed ? '그날은 쉬는 날이에요' : access === '통제' ? '지금은 통제 중이에요' : '사유지예요'}
      onClose={onClose}
    >
      <div className={styles.text}>
        <strong>{name}</strong>
        {closed && date && closedDays && (
          <>
            <p>
              고른 날은 {monthDay(date)} {weekday(date)}이에요.
              <br />
              쉬는 날: {closedDaysText(closedDays)}
            </p>
            <small>쉬는 날은 바뀔 수 있으니 가기 전에 한 번 더 확인해 주세요.</small>
          </>
        )}
        {warnings.includes('RESTRICTED') && (
          <p>
            {access === '통제'
              ? '지금은 통제 중이라 들어가지 못할 수 있어요. 가기 전에 확인해 주세요.'
              : '사유지라 들어가지 못할 수 있어요. 허락 없이 들어가지 말아 주세요.'}
          </p>
        )}
      </div>
      {/* 창이 열리면 첫 단추에 키보드가 놓인다. 넣지 않는 쪽을 앞에 둔다 */}
      <div className={styles.pick}>
        <Button look="ink" onClick={close}>
          {closed ? '다른 날 고르기' : '넣지 않기'}
        </Button>
        <Button
          onClick={() => {
            close();
            onGo();
          }}
        >
          그래도 넣기
        </Button>
      </div>
    </Dialog>
  );
}
