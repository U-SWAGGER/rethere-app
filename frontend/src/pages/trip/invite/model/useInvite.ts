import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';

/** 수락하기 전에는 이것만 보인다. 이미 수락했으면 expiresAt이 null이다 */
type Invite = { title: string; inviterName: string; expiresAt: string | null };

/** 내가 받은 초대를 불러오고 수락한다. ended는 끝났거나 취소됐거나 내 것이 아닌 초대다 */
export function useInvite(tripId: string) {
  const { openLogin } = useAuth();
  const navigate = useNavigate();
  const [invite, setInvite] = useState<Invite>();
  const [failure, setFailure] = useState<'ended' | 'error'>();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [tries, setTries] = useState(0);
  const sending = useRef(false);
  const path = `/api/trips/${encodeURIComponent(tripId)}/invites/me`;
  const expired = () => openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');

  useEffect(() => {
    let old = false;
    setInvite(undefined);
    setFailure(undefined);
    setError('');
    api<Invite>(path).then(
      (found) => !old && setInvite(found),
      (e) => {
        if (old) return;
        const status = e instanceof ApiError ? e.status : 0;
        if (status === 401) expired();
        // 숫자가 아닌 주소는 400이다
        setFailure(status === 404 || status === 400 ? 'ended' : 'error');
      },
    );
    return () => {
      old = true;
    };
    // openLogin은 로그인 상태가 바뀔 때마다 새로 만들어진다. 그때 다시 부르지 않는다
  }, [path, tries]);

  const accept = async () => {
    if (sending.current) return;
    sending.current = true;
    setBusy(true);
    setError('');
    try {
      const { tripId: joined } = await api<{ tripId: number }>(`${path}/accept`, 'POST');
      // 여행 화면이 이름만 적어 둔 사람 가운데 본인이 있는지 묻는다
      navigate(`/trips/${joined}`, { replace: true, state: { joined: true } });
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) expired();
      else if (status === 404) setFailure('ended');
      else setError('수락하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    sending.current = false;
    setBusy(false);
  };

  return { invite, failure, error, busy, accept, retry: () => setTries((n) => n + 1) };
}
