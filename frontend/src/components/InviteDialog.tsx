import { useCallback, useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { withTag } from '@/shared/lib';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';
import InviteFriends from './InviteFriends';

// onInvited는 불렀을 때마다 부른다
type Props = { tripId: number; onInvited: () => void; onClose: () => void };

const CODE_LENGTH = 8;

// 만든 사람이 일행을 부르는 창. 친구를 고르거나, 친구가 아니면 친구 코드를 적는다
export default function InviteDialog({ tripId, onInvited, onClose }: Props) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const [code, setCode] = useState('');
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();
  // 코드로 부르면 친구 목록의 "초대함"도 바뀌어야 해서 다시 불러온다
  const [invited, setInvited] = useState(0);
  // 단추를 꺼 두면 키보드의 위치가 사라져서 두 번 누른 것만 막는다
  const busy = useRef(false);

  const login = useCallback(() => {
    ref.current?.close();
    openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
  }, [openLogin]);

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  const invite = async (e: FormEvent) => {
    e.preventDefault();
    if (busy.current) return;
    if (code.length !== CODE_LENGTH) return setMessage({ text: '코드 여덟 자리를 모두 적어 주세요.', error: true });
    busy.current = true;
    setMessage(undefined);
    try {
      const { nickname, tag, sent } = await api<{ nickname: string; tag: string; sent: boolean }>(
        `/api/trips/${tripId}/invites`,
        'POST',
        { code },
      );
      const who = withTag(nickname, tag);
      setCode('');
      setMessage({
        text: sent
          ? `${who} 님을 초대했어요. 7일 안에 수락하면 일행이 돼요.`
          : `${who} 님은 이미 초대했어요. 답을 기다리고 있어요.`,
      });
      setInvited((n) => n + 1);
      onInvited();
    } catch (err) {
      const status = err instanceof ApiError ? err.status : 0;
      if (status === 401) login();
      else
        setMessage({
          text:
            {
              400: '초대할 수 없는 코드예요. 내 코드가 아닌지, 잘못 적지 않았는지 확인해 주세요.',
              404: '없는 코드예요. 다시 확인해 주세요.',
              409: '이미 함께 가는 사람이에요.',
              429: '오늘은 코드로 더 초대할 수 없어요. 내일 다시 해 주세요.',
            }[status] ?? '초대하지 못했어요. 잠시 뒤에 다시 눌러 주세요.',
          error: true,
        });
    }
    busy.current = false;
  };

  return (
    <dialog ref={ref} className="dlg" aria-label="일행 초대" onClose={onClose}>
      <div style={{ marginBottom: '14px', display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
        <h2 className="h2" style={{ fontSize: '23px' }}>
          일행 초대
        </h2>
        <button
          type="button"
          className="ib"
          style={{ flex: 'none', margin: '-6px -8px 0 0' }}
          aria-label="닫기"
          onClick={() => ref.current?.close()}
        >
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
      <p className="sub">상대가 수락하면 일정을 함께 수정하고 정산과 메모를 같이 써요.</p>
      <InviteFriends tripId={tripId} invited={invited} onInvited={onInvited} onLogin={login} />
      <form style={{ marginTop: '18px' }} onSubmit={invite}>
        <label className="lab" htmlFor="invite-code">
          친구 코드
        </label>
        <div style={{ display: 'flex', gap: '8px' }}>
          <input
            id="invite-code"
            className="fld"
            maxLength={CODE_LENGTH}
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            aria-describedby="invite-code-help"
            value={code}
            onChange={(e) => setCode(e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, ''))}
            placeholder="여덟 자리"
          />
          <button type="submit" className="btn pri" style={{ flex: 'none' }}>
            초대
          </button>
        </div>
        <p id="invite-code-help" className="cap" style={{ marginTop: '8px' }}>
          친구가 아니어도 부를 수 있어요. 코드는 상대의 ‘친구’ 화면에 있어요.
        </p>
        <p role={message?.error ? 'alert' : 'status'} className={message?.error ? 'bad' : 'cap'} style={{ marginTop: '8px' }}>
          {message?.text}
        </p>
      </form>
    </dialog>
  );
}
