import { useId, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import { Button, Chips, Dialog } from '@/shared/ui';
import { PLACE_REASONS, REVIEW_REASONS } from '../model/reasons';
import styles from './ReportDialog.module.css';

/** 리뷰면 신고, 장소면 정보 고치기 요청이다 */
export type Target = { reviewId: number } | { placeId: number };

const NOTE_MAX = 200;

const REVIEW = {
  title: '무엇이 문제인가요?',
  reasons: REVIEW_REASONS,
  send: '신고 보내기',
  help: '운영자가 살펴보고 문제가 있으면 숨겨요.',
  done: '신고를 받았어요',
  after: '운영자가 살펴볼게요.',
};
const PLACE = {
  title: '무엇이 다른가요?',
  reasons: PLACE_REASONS,
  send: '알려 주기',
  help: '직접 다녀왔다면 리뷰로 남겨 주세요. 지금 모습도 함께 알릴 수 있어요.',
  done: '운영자에게 알렸어요',
  after: '확인하고 고칠게요.',
};

const FAILED: Record<number, string> = {
  404: '그사이 지워졌거나 볼 수 없게 됐어요.',
  409: '그사이 지워졌거나 볼 수 없게 됐어요.',
  429: '하루에 보낼 수 있는 만큼 모두 보냈어요. 내일 다시 보내 주세요.',
};

export function ReportDialog({ target, onClose }: { target: Target; onClose: () => void }) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const id = useId();
  const [reason, setReason] = useState('');
  const [note, setNote] = useState('');
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);
  const forPlace = 'placeId' in target;
  const text = forPlace ? PLACE : REVIEW;

  const send = async (e: FormEvent) => {
    e.preventDefault();
    if (sending) return;
    setSending(true);
    setError('');
    try {
      await api('/api/reports', 'POST', { ...target, reason, ...(forPlace && { note }) });
      setSent(true);
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        ref.current?.close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else setError(FAILED[status] ?? '보내지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    setSending(false);
  };

  return (
    <Dialog ref={ref} title={sent ? text.done : text.title} onClose={onClose}>
      {sent ? (
        <p role="status">{text.after}</p>
      ) : (
        <form className={styles.form} onSubmit={send}>
          <Chips
            label={text.title}
            options={Object.entries(text.reasons).map(([value, label]) => ({ value, label }))}
            value={reason}
            onChange={setReason}
          />
          {forPlace && (
            <label htmlFor={`${id}-note`}>
              <span>
                자세히 알려 주세요 <small>선택</small>
              </span>
              <textarea
                id={`${id}-note`}
                maxLength={NOTE_MAX}
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder="예: 입구가 뒤쪽으로 바뀌었어요"
              />
            </label>
          )}
          {error && (
            <p role="alert" className={styles.error}>
              {error}
            </p>
          )}
          <Button look="ink" type="submit" disabled={!reason || sending}>
            {text.send}
          </Button>
          <small>{text.help}</small>
        </form>
      )}
    </Dialog>
  );
}
