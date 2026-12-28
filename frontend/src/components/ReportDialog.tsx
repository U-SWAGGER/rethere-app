import { useEffect, useRef, useState } from 'react';
import type { FormEvent, ReactNode } from 'react';
import { useNavigate } from 'react-router';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';

/** 리뷰면 신고, 장소면 정보 고치기 요청이다 */
type Target = { reviewId: number } | { placeId: number };

const NOTE_MAX = 200;

const REVIEW = {
  title: '무엇이 문제인가요?',
  reasons: { NOT_VISITED: '가지 않고 쓴 것 같아요', FACE: '사람 얼굴이 보여요', AD: '광고예요', OTHER: '그 밖에' },
  send: '신고 보내기',
  help: '운영자가 살펴보고 문제가 있으면 숨겨요.',
  done: '신고를 받았어요',
  after: '운영자가 살펴볼게요.',
};
const PLACE = {
  title: '무엇이 다른가요?',
  reasons: {
    GONE: '없어졌어요',
    NO_ENTRY: '들어갈 수 없어요',
    WRONG_LOCATION: '위치가 달라요',
    WRONG_CLOSED_DAYS: '쉬는 날이 달라요',
    WRONG_WORK: '작품이 달라요',
  },
  send: '알려 주기',
  help: '직접 다녀왔다면 리뷰로 남겨 주세요. 지금 모습도 함께 알릴 수 있어요.',
  done: '운영자에게 알렸어요',
  after: '확인하고 고칠게요.',
};

/** 여는 함수와 창. 로그인하지 않았으면 로그인 창을, 가입을 끝내지 않았으면 가입 화면을 연다. */
export function useReport(): [(target: Target) => void, ReactNode] {
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  const [target, setTarget] = useState<Target>();
  const open = (next: Target) => {
    if (me?.joined) setTarget(next);
    else if (me) navigate('/join');
    else openLogin();
  };
  return [open, target && <ReportDialog target={target} onClose={() => setTarget(undefined)} />];
}

function ReportDialog({ target, onClose }: { target: Target; onClose: () => void }) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const [reason, setReason] = useState('');
  const [note, setNote] = useState('');
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);
  const forPlace = 'placeId' in target;
  const text = forPlace ? PLACE : REVIEW;

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);
  const close = () => ref.current?.close();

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
        close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else if (status === 429) setError('하루에 보낼 수 있는 만큼 모두 보냈어요. 내일 다시 보내 주세요.');
      else if (status === 404 || status === 409) setError('그사이 지워졌거나 볼 수 없게 됐어요.');
      else setError('보내지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    setSending(false);
  };

  return (
    <dialog ref={ref} className="dlg" aria-labelledby="report-title" onClose={onClose}>
      <div style={{ marginBottom: '14px', display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '12px' }}>
        <h2 className="h2" id="report-title" style={{ fontSize: '23px' }}>
          {sent ? text.done : text.title}
        </h2>
        <button type="button" className="ib" style={{ flex: 'none', margin: '-6px -8px 0 0' }} aria-label="닫기" onClick={close}>
          <svg
            width="22"
            height="22"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
          >
            <path d="M6 6l12 12M18 6 6 18" />
          </svg>
        </button>
      </div>
      {sent ? (
        <p role="status" className="sub">
          {text.after}
        </p>
      ) : (
        <form onSubmit={send}>
          <div className="chips" role="group" aria-labelledby="report-title">
            {Object.entries(text.reasons).map(([key, label]) => (
              <button key={key} type="button" className="chip" aria-pressed={reason === key} onClick={() => setReason(key)}>
                {label}
              </button>
            ))}
          </div>
          {forPlace && (
            <>
              <label className="lab" htmlFor="report-note" style={{ marginTop: '18px' }}>
                자세히 알려 주세요 <span className="cap">선택</span>
              </label>
              <textarea
                id="report-note"
                className="fld"
                maxLength={NOTE_MAX}
                style={{ height: '104px', padding: '12px 14px', resize: 'vertical', display: 'block' }}
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder="예: 입구가 뒤쪽으로 바뀌었어요"
              />
            </>
          )}
          {error && (
            <p role="alert" className="bad" style={{ marginTop: '12px' }}>
              {error}
            </p>
          )}
          <button
            type="submit"
            className="btn pri"
            style={{ width: '100%', marginTop: '20px', ...(!reason && { opacity: 0.45, cursor: 'not-allowed' }) }}
            disabled={!reason || sending}
          >
            {text.send}
          </button>
          <p className="cap" style={{ marginTop: '10px' }}>
            {text.help}
          </p>
        </form>
      )}
    </dialog>
  );
}
