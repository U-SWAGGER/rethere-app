import { useCallback, useEffect, useRef, useState } from 'react';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';
import { until } from '../dates';
import { canShareKakao, shareKakao } from '../kakaoShare';
import CopyLink from './CopyLink';
import InviteFriends from './InviteFriends';

type Link = { key: string; expiresAt: string };
// onInvited는 친구를 불렀을 때마다 부른다
type Props = { tripId: number; title: string; onInvited: () => void; onClose: () => void };

// 만든 사람이 일행을 부르는 창
export default function InviteDialog({ tripId, title, onInvited, onClose }: Props) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const [link, setLink] = useState<Link>();
  const [error, setError] = useState('');
  // 단추를 꺼 두면 키보드의 위치가 사라져서 두 번 누른 것만 막는다
  const busy = useRef(false);

  const login = useCallback(() => {
    ref.current?.close();
    openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
  }, [openLogin]);

  // 쓸 수 있는 링크가 있으면 같은 것이 온다. renew면 새로 만들고 이전 링크는 끝난다
  const load = useCallback(
    async (renew: boolean) => {
      if (busy.current) return;
      busy.current = true;
      setError('');
      try {
        setLink(await api<Link>(`/api/trips/${tripId}/invites`, 'POST', { renew }));
      } catch (e) {
        if (e instanceof ApiError && e.status === 401) login();
        else setError('링크를 만들지 못했어요. 잠시 뒤에 다시 해 주세요.');
      }
      busy.current = false;
    },
    [tripId, login],
  );

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
    load(false);
  }, [load]);

  const sendKakao = async ({ key, expiresAt }: Link) => {
    if (busy.current) return;
    busy.current = true;
    setError('');
    try {
      const opened = await shareKakao({
        text: `‘${title}’에 함께 가요!\n수락하면 일정을 함께 짤 수 있어요. ${until(expiresAt)}까지 쓸 수 있는 초대예요.`,
        path: `/invites/${key}`,
        button: '초대 보기',
      });
      if (!opened) setError('준비하는 데 시간이 걸렸어요. 한 번 더 눌러 주세요.');
    } catch {
      setError('카카오톡을 열지 못했어요. 초대 링크를 복사해서 보내 주세요.');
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
      <p className="sub">수락하면 일정을 함께 수정하고 정산과 메모를 같이 써요.</p>
      <InviteFriends tripId={tripId} onInvited={onInvited} onLogin={login} />
      <strong style={{ display: 'block', margin: '18px 0 8px', fontWeight: '600' }}>초대 링크</strong>
      {canShareKakao && (
        <button
          type="button"
          className="btn sec2"
          style={{ width: '100%', marginBottom: '8px' }}
          disabled={!link}
          onClick={() => sendKakao(link!)}
        >
          카카오톡으로 초대
        </button>
      )}
      {/* 링크가 바뀌면 "복사했어요"도 지운다 */}
      <CopyLink key={link?.key} label="초대 링크" path={link && `/invites/${link.key}`} />
      {link && (
        <>
          <p className="cap">{until(link.expiresAt)}까지 쓸 수 있어요. 링크를 받은 사람은 누구나 수락할 수 있어요.</p>
          <div style={{ marginTop: '14px', paddingTop: '14px', borderTop: '1px solid var(--line)' }}>
            <button type="button" className="txt" style={{ fontSize: '15px' }} onClick={() => load(true)}>
              새 링크 만들기
            </button>
            <p className="cap">새로 만들면 전에 보낸 링크는 바로 끝나요.</p>
          </div>
        </>
      )}
      {error && (
        <p role="alert" className="bad" style={{ marginTop: '8px' }}>
          {error}
        </p>
      )}
    </dialog>
  );
}
