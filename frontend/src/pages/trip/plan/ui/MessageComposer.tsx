import { useRef, useState } from 'react';
import { basicMessage, blanks, canShareKakao, KAKAO_LIMIT, KINDS, openKakao, toKakao } from '@/features/send-message';
import type { Kind, MessageTrip } from '@/features/send-message';
import { Button, Chips, Icon } from '@/shared/ui';
import styles from './MessageComposer.module.css';
import parts from './Parts.module.css';

/** 정산 메시지에 넣을 값의 상태. blocked는 서버가 정산을 계산할 수 없는 것(409)이다 */
export type CostState = 'ready' | 'loading' | 'failed' | 'blocked';
const PROBLEM = {
  failed: '지출과 정산을 불러오지 못해 정산 메시지를 채우지 못했어요.',
  blocked: '정산을 계산할 수 없어요. 지출의 낸 사람을 확인해 주세요.',
};

/** 일정 보기 링크의 상태. 만든 사람만 만들 수 있어서 다른 일행은 none이다 */
export type PlanState = 'none' | 'ready' | 'loading' | 'failed';

/** 고른 상황과 고친 글. base는 고치기 시작할 때의 기본 문구다. 지금 것과 다르면 그사이 여행이 바뀐 것이다 */
export type Writing = { kind: Kind; drafts: Partial<Record<Kind, { text: string; base: string }>> };
export const NEW_WRITING: Writing = { kind: 'cost', drafts: {} };

type Props = {
  trip: MessageTrip;
  cost: CostState;
  plan: PlanState;
  writing: Writing;
  onWrite: (next: Writing) => void;
  onRetry: () => void;
  onRetryPlan: () => void;
};

// 메시지 작성. 고친 글은 탭을 옮겨도 남게 여행 화면이 들고 있다. 서버나 브라우저에는 저장하지 않는다. 계좌가 들어갈 수 있다
export default function MessageComposer({ trip, cost, plan, writing, onWrite, onRetry, onRetryPlan }: Props) {
  const { kind, drafts } = writing;
  const [result, setResult] = useState<{ text: string; error?: boolean }>();
  const box = useRef<HTMLTextAreaElement>(null);

  const base = basicMessage(kind, trip);
  const draft = drafts[kind];
  // 새 금액이나 보기 링크를 받기 전에는 보내지 않는다. 고치던 글은 그대로 보여준다
  const wait = (kind === 'cost' && cost !== 'ready') || (kind === 'plan' && plan === 'loading');
  const text = draft?.text ?? (wait && kind === 'cost' && !trip.expenses.length ? '' : base);
  const empty = wait || !text.trim();
  const missing = blanks(text);

  const notes: string[] = [];
  if (!wait && draft && draft.base !== base) {
    notes.push(
      kind === 'cost'
        ? '지출이 바뀌었어요. 기본 문구로 되돌리면 새 금액으로 채워져요.'
        : '여행이 바뀌었어요. 기본 문구로 되돌리면 새 내용으로 채워져요.',
    );
  }
  if (text.length > KAKAO_LIMIT) {
    notes.push(`${KAKAO_LIMIT}자가 넘어 카카오톡으로는 보낼 수 없어요. 복사하거나 다른 앱으로 보내 주세요.`);
  }
  if (kind === 'cost' && !wait && !trip.expenses.length) notes.push('여행 정산에 지출을 적으면 내역과 총액이 채워져요.');
  if (kind === 'plan' && plan === 'none') notes.push('보기 링크는 여행을 만든 사람만 넣을 수 있어요.');
  if (missing.length) notes.push(`아직 빈칸이에요: ${missing.join(', ')}`);

  const edit = (next?: string) => {
    const edited = next === undefined || next === base ? undefined : { text: next, base: draft?.base ?? base };
    onWrite({ kind, drafts: { ...drafts, [kind]: edited } });
    setResult(undefined);
  };

  const copy = async (done: string) => {
    let copied = true;
    try {
      await navigator.clipboard.writeText(text);
    } catch {
      // 복사를 막은 브라우저에서는 글 상자를 골라 복사한다
      box.current?.focus();
      box.current?.select();
      copied = document.execCommand('copy');
    }
    setResult(copied ? { text: done } : { text: '복사하지 못했어요. 글을 직접 선택해 복사해 주세요.', error: true });
  };

  // 공유 창이 없거나 열리지 않으면 복사해서 붙여 넣게 한다
  const share = async () => {
    setResult(undefined);
    try {
      await navigator.share({ text });
    } catch (e) {
      if (e instanceof DOMException && e.name === 'AbortError') return; // 사용자가 닫았다
      await copy('메시지를 복사했어요. 보낼 앱에 붙여 넣어 주세요.');
    }
  };

  const sendKakao = async () => {
    setResult(undefined);
    const problem = await openKakao(toKakao(text, trip), '복사하거나 다른 앱으로 보내 주세요.');
    if (problem) setResult({ text: problem, error: true });
  };

  return (
    <section className={parts.panel} aria-labelledby="message-title">
      <h2 id="message-title">메시지 작성</h2>
      <div className={styles.kinds}>
        <Chips
          label="어떤 메시지인가요"
          options={KINDS.map((k) => ({ value: k.kind, label: k.label }))}
          value={kind}
          onChange={(next: Kind) => {
            onWrite({ kind: next, drafts });
            setResult(undefined);
          }}
        />
      </div>
      <div className={`${parts.head} ${styles.title}`}>
        <label htmlFor="message-text" className={parts.label}>
          보낼 메시지{' '}
          <small>
            {text.length} / {KAKAO_LIMIT}
          </small>
        </label>
        {draft && !wait && (
          <button type="button" className={parts.text} onClick={() => edit()}>
            기본 문구로 되돌리기
          </button>
        )}
      </div>
      <textarea
        id="message-text"
        ref={box}
        className={`${parts.input} ${styles.message}`}
        value={text}
        readOnly={wait}
        onChange={(e) => edit(e.target.value)}
        placeholder={kind === 'free' ? '하고 싶은 말을 적어 주세요' : wait && cost === 'loading' ? '지출과 정산을 불러오고 있어요' : ''}
      />
      <div className={styles.notes} aria-live="polite">
        {notes.map((note) => (
          <p key={note}>{note}</p>
        ))}
      </div>
      {kind === 'cost' && (cost === 'failed' || cost === 'blocked') && (
        <p role="alert" className={parts.error}>
          {PROBLEM[cost]}{' '}
          <button type="button" className={parts.text} onClick={onRetry}>
            다시 불러오기
          </button>
        </p>
      )}
      {kind === 'plan' && plan === 'failed' && (
        <p role="alert" className={parts.error}>
          보기 링크를 만들지 못했어요. 이대로 보내면 링크가 빠져요.{' '}
          <button type="button" className={parts.text} onClick={onRetryPlan}>
            다시 만들기
          </button>
        </p>
      )}
      <div className={styles.send}>
        {canShareKakao && (
          <Button look="ink" disabled={empty || text.length > KAKAO_LIMIT} onClick={sendKakao}>
            <Icon name="send" size={17} />
            카카오톡으로 보내기
          </Button>
        )}
        <Button disabled={empty} onClick={() => copy('복사했어요.')}>
          <Icon name="copy" size={17} />
          복사하기
        </Button>
        <Button disabled={empty} onClick={share}>
          <Icon name="share" size={17} />
          다른 앱
        </Button>
      </div>
      {result && (
        <p role={result.error ? 'alert' : 'status'} className={result.error ? parts.error : parts.sub}>
          {result.text}
        </p>
      )}
      {kind === 'cost' && <p className={parts.hint}>보내기 전에 일행이 아닌 사람이 있는 방인지 확인하세요.</p>}
      {kind === 'plan' && trip.planUrl && (
        <p className={parts.hint}>
          링크를 받은 사람은 누구나 일정을 볼 수 있고, 보낸 뒤에는 끌 수 없어요. 장소에 적은 메모도 보여요.
        </p>
      )}
    </section>
  );
}
