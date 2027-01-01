import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { rememberPage, useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { MyEditRequest } from '@/shared/api';
import { Button } from '@/shared/ui';
import styles from './EditRequest.module.css';

const FIRST: MyEditRequest = { state: 'NONE', canAsk: true };

function text({ state, canAsk }: MyEditRequest) {
  if (state === 'JOINED') return '함께 가는 여행이에요. 일정을 바로 수정할 수 있어요.';
  if (state === 'PENDING') return '편집을 요청했어요. 만든 사람이 승인하면 알림으로 알려 드릴게요.';
  if (!canAsk) return '더는 편집을 요청할 수 없어요. 일정은 계속 볼 수 있어요.';
  if (state === 'REJECTED') return '편집 요청이 거절됐어요. 일정은 계속 볼 수 있어요.';
  return '함께 수정하고 싶다면 편집을 요청해 보세요. 만든 사람이 승인하면 일행이 돼요.';
}

// 보기 링크로 들어온 사람이 편집을 요청하는 자리. 거절은 알림 없이 여기에만 보인다
export default function AskToEdit({ shareKey }: { shareKey: string }) {
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  const memberId = me?.joined ? me.id : undefined;
  const [mine, setMine] = useState<MyEditRequest>();
  const [error, setError] = useState('');
  const busy = useRef(false);
  const path = `/api/shared/${encodeURIComponent(shareKey)}/edit-request`;

  useEffect(() => {
    let open = true;
    setMine(undefined);
    setError('');
    if (memberId !== undefined)
      api<MyEditRequest>(path).then(
        (m) => open && setMine(m),
        // 상태를 몰라도 요청은 할 수 있게 둔다. 이미 요청했으면 서버가 지금 상태를 준다
        () => open && setMine(FIRST),
      );
    return () => {
      open = false;
    };
  }, [memberId, path]);

  const ask = async () => {
    // 로그인과 가입을 마치면 이 일정으로 돌아온다. 돌아와서 다시 누른다
    if (!me) return openLogin(undefined, undefined, '편집을 요청하려면');
    if (!me.joined) {
      rememberPage();
      return navigate('/join');
    }
    if (busy.current) return;
    busy.current = true;
    setError('');
    try {
      setMine(await api<MyEditRequest>(path, 'POST'));
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 429) setMine((m) => ({ state: m?.state ?? 'NONE', canAsk: false }));
      else if (status === 404) setError('그사이 지워진 여행이에요.');
      else setError('요청하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    busy.current = false;
  };

  const now = memberId === undefined ? FIRST : mine;
  if (me === undefined || !now) return null;
  return (
    <section className={styles.ask} aria-label="편집 요청">
      <p role="status">{text(now)}</p>
      {now.tripId !== undefined && <Link to={`/trips/${now.tripId}`}>일정 열기</Link>}
      {now.canAsk && <Button onClick={ask}>{now.state === 'REJECTED' ? '다시 요청' : '편집 요청'}</Button>}
      {error && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
    </section>
  );
}
