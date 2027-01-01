import { useState } from 'react';
import { won } from '@/entities/settlement';
import type { cards } from '@/entities/settlement';
import { Button } from '@/shared/ui';
import styles from './PersonCard.module.css';

// 한 사람이 보내거나 받을 돈. 내가 보낼 금액만 복사할 수 있다
export default function PersonCard({ person }: { person: ReturnType<typeof cards>[number] }) {
  const [copied, setCopied] = useState<'done' | 'failed'>();

  const copy = (amount: number) => {
    setCopied(undefined);
    // 안전한 주소(https)가 아니면 clipboard가 없어서 바로 던진다
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(String(amount)))
      .then(
        () => setCopied('done'),
        () => setCopied('failed'),
      );
  };

  return (
    <section className={styles.card} data-me={person.me} aria-labelledby={`member-${person.id}`}>
      <div className={styles.head}>
        <span className={styles.face} data-name-only={person.status === 'NAME_ONLY'} aria-hidden="true">
          {[...person.name][0]}
        </span>
        <h2 id={`member-${person.id}`}>
          {person.name}
          {person.me && <small> 나</small>}
        </h2>
        <strong>{person.sum}</strong>
      </div>
      {person.lines.length === 0 && <p className={styles.none}>정산할 금액이 없습니다</p>}
      {person.lines.map(({ transfer, title, copyable }) => (
        <div key={`${transfer.fromId}-${transfer.toId}`} className={styles.line}>
          <span>{title}</span>
          <b>{won(transfer.amount)}</b>
          {copyable && (
            <Button aria-label={`${title} 복사`} onClick={() => copy(transfer.amount)}>
              금액 복사
            </Button>
          )}
        </div>
      ))}
      <p role="status" className={styles.done}>
        {copied === 'done' && '금액을 복사했어요.'}
      </p>
      {copied === 'failed' && (
        <p role="alert" className={styles.failed}>
          복사하지 못했어요. 금액을 직접 적어 주세요.
        </p>
      )}
    </section>
  );
}
