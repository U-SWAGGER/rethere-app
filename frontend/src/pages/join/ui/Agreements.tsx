import { useId, useState } from 'react';
import { Button, Icon } from '@/shared/ui';
import { OPTIONAL, REQUIRED } from '../model/agreements';
import type { Agreed, Agreement } from '../model/agreements';
import styles from './Join.module.css';
import LegalDialog from './LegalDialog';
import { WORDS } from './words';

type Props = {
  agreed: Agreed;
  all: boolean;
  ready: boolean;
  onToggle: (key: Agreement) => void;
  onToggleAll: () => void;
};

const Box = () => (
  <i className={styles.box}>
    <Icon name="check" size={14} stroke={3.2} />
  </i>
);

// 첫째 단계. 필수 셋과 선택 셋을 나눠 보여 준다
export default function Agreements({ agreed, all, ready, onToggle, onToggleAll }: Props) {
  const id = useId();
  const [reading, setReading] = useState<Agreement>();
  const legal = reading && WORDS[reading].full;

  const row = (key: Agreement, kind: '필수' | '선택') => {
    const { text, full, note } = WORDS[key];
    return (
      <li key={key}>
        <div>
          <button
            type="button"
            className={styles.check}
            role="checkbox"
            aria-checked={agreed[key]}
            aria-describedby={note ? `${id}-${key}` : undefined}
            onClick={() => onToggle(key)}
          >
            <Box />
            <span>
              <b data-kind={kind}>{kind}</b> {text}
            </span>
          </button>
          {full && (
            <button type="button" className={styles.open} aria-label={`${full.title} 보기`} onClick={() => setReading(key)}>
              <Icon name="chevron-right" size={20} />
            </button>
          )}
        </div>
        {note && <p id={`${id}-${key}`}>{note}</p>}
      </li>
    );
  };

  return (
    <>
      <div className={styles.agreements}>
        <button type="button" className={`${styles.check} ${styles.all}`} role="checkbox" aria-checked={all} onClick={onToggleAll}>
          <Box />
          <span>
            <strong>전체 동의</strong> <small>선택 항목도 함께 동의해요</small>
          </span>
        </button>
        <ul>
          {REQUIRED.map((key) => row(key, '필수'))}
          {OPTIONAL.map((key) => row(key, '선택'))}
        </ul>
      </div>
      <p className={styles.hint}>
        동의하지 않을 수 있어요. 필수 항목에 동의하지 않으면 가입할 수 없지만, 작품과 촬영지는 그대로 볼 수 있어요.
      </p>
      <Button look="ink" type="submit" disabled={!ready}>
        동의하고 계속하기
      </Button>
      {legal && (
        <LegalDialog title={legal.title} onClose={() => setReading(undefined)}>
          <legal.Text />
        </LegalDialog>
      )}
    </>
  );
}
