import { useState } from 'react';
import { withNames } from '@/entities/settlement';
import { canShareKakao, openKakao, settlementToKakao } from '@/features/send-message';
import type { Settlement, Trip } from '@/shared/api';
import { Button } from '@/shared/ui';
import styles from './Settlement.module.css';

// 카카오톡으로 정산 내역 보내기. 카카오의 키가 없거나 적은 지출이 없으면 보이지 않는다
export default function ShareKakao({ trip, settlement }: { trip: Trip; settlement: Settlement }) {
  const [problem, setProblem] = useState<string>();
  if (!canShareKakao || settlement.total === 0) return null;

  const send = async () => {
    setProblem(undefined);
    setProblem(
      await openKakao(
        settlementToKakao({ ...trip, settlement: withNames(settlement) }),
        '여행의 메시지 작성에서 복사해 보내 주세요.',
      ),
    );
  };

  return (
    <>
      <Button look="ink" onClick={send}>
        카카오톡으로 정산 내역 공유
      </Button>
      {problem && (
        <p role="alert" className={styles.problem}>
          {problem}
        </p>
      )}
      <p>보내기 전에 일행이 아닌 사람이 있는 방인지 확인하세요.</p>
    </>
  );
}
