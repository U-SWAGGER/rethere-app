import { useCallback, useEffect, useRef, useState } from 'react';
import { api, ApiError } from '../api';

// GET /api/trips/{id}/invites/friends. id는 사용자가 아니라 친구 줄의 번호다. LEFT는 나갔지만 정산에 남아 있어서 링크로만 부른다
type InviteFriend = { id: number; nickname: string; state: 'NONE' | 'INVITED' | 'LEFT' };

type Props = { tripId: number; onInvited: () => void; onLogin: () => void };

// 일행 초대 창에서 친구를 골라 부르는 부분
export default function InviteFriends({ tripId, onInvited, onLogin }: Props) {
  const [friends, setFriends] = useState<InviteFriend[]>();
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();
  const busy = useRef(false);
  const url = `/api/trips/${tripId}/invites/friends`;

  const load = useCallback(() => api<InviteFriend[]>(url).then(setFriends), [url]);

  useEffect(() => {
    // 로그인이 풀린 것은 초대 링크를 만드는 쪽에서 알린다
    load().catch(() => setMessage({ text: '친구를 불러오지 못했어요. 창을 닫고 다시 열어 주세요.', error: true }));
  }, [load]);

  const invite = async (f: InviteFriend) => {
    if (busy.current || f.state !== 'NONE') return;
    busy.current = true;
    setMessage(undefined);
    try {
      await api(`${url}/${f.id}`, 'POST');
      setFriends((list) => list?.map((x) => (x.id === f.id ? { ...x, state: 'INVITED' } : x)));
      setMessage({ text: `${f.nickname} 님을 초대했어요. 7일 안에 수락하면 일행이 돼요.` });
      onInvited();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) onLogin();
      else if (status === 404 || status === 409) {
        // 그사이 친구를 끊었거나 이미 들어왔다
        await load().catch(() => {});
        setMessage({ text: '초대하지 못했어요. 그사이 바뀐 것이 있으니 목록을 다시 확인해 주세요.', error: true });
      } else setMessage({ text: '초대하지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
    }
    busy.current = false;
  };

  return (
    <section aria-label="친구 초대" style={{ marginTop: '18px' }}>
      <strong style={{ display: 'block', fontWeight: '600' }}>친구</strong>
      {friends && friends.length > 0 && (
        <ul style={{ margin: '0 -5px', padding: '0 5px', listStyle: 'none', maxHeight: '236px', overflowY: 'auto' }}>
          {friends.map((f) => (
            <li key={f.id} className="lrow">
              <span className="av" aria-hidden="true">
                {[...f.nickname][0]}
              </span>
              <span style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
                <strong style={{ fontWeight: '600' }}>{f.nickname}</strong>
                {f.state === 'LEFT' && (
                  <span className="cap" style={{ display: 'block' }}>
                    나간 사람이에요. 초대 링크를 보내 주세요
                  </span>
                )}
              </span>
              {f.state !== 'LEFT' && (
                // 부른 뒤에 단추를 끄면 키보드의 위치가 사라져서 aria-disabled로 둔다
                <button
                  type="button"
                  className="btn sec2"
                  style={{
                    minHeight: '44px',
                    padding: '0 16px',
                    fontSize: '15px',
                    ...(f.state === 'INVITED' && { opacity: 0.55, cursor: 'default' }),
                  }}
                  aria-disabled={f.state === 'INVITED'}
                  aria-label={`${f.nickname} 님 ${f.state === 'INVITED' ? '초대함' : '초대'}`}
                  onClick={() => invite(f)}
                >
                  {f.state === 'INVITED' ? '초대함' : '초대'}
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      {friends?.length === 0 && (
        <p className="cap" style={{ padding: '10px 0' }}>
          부를 수 있는 친구가 없어요.
        </p>
      )}
      <p role={message?.error ? 'alert' : 'status'} className={message?.error ? 'bad' : 'cap'} style={{ marginTop: '8px' }}>
        {message?.text}
      </p>
    </section>
  );
}
