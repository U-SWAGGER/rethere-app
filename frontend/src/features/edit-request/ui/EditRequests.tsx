import { useCallback, useEffect, useRef, useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { EditRequest } from '@/shared/api';
import { ago, withTag } from '@/shared/lib';
import { Button } from '@/shared/ui';
import styles from './EditRequest.module.css';

// 만든 사람이 편집 요청을 승인하거나 거절하는 자리. 요청이 없으면 보이지 않는다. 승인하면 일행 목록이 바뀌므로 onApproved를 부른다
export default function EditRequests({ tripId, onApproved }: { tripId: number; onApproved: () => void }) {
  const { openLogin } = useAuth();
  const [list, setList] = useState<EditRequest[]>([]);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();
  const busy = useRef(false);
  const box = useRef<HTMLElement>(null);
  const url = `/api/trips/${tripId}/edit-requests`;

  const load = useCallback(() => api<EditRequest[]>(url).then(setList), [url]);
  useEffect(() => {
    load().catch(() => setMessage({ text: '편집 요청을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.', error: true }));
  }, [load]);

  const answer = async (r: EditRequest, action: 'approve' | 'reject') => {
    if (busy.current) return;
    busy.current = true;
    setMessage(undefined);
    try {
      await api(`${url}/${r.id}/${action}`, 'POST');
      setList((old) => old.filter((x) => x.id !== r.id));
      setMessage({
        text:
          action === 'approve'
            ? `${r.nickname} 님이 일행이 됐어요. 이제 함께 수정할 수 있어요.`
            : `${r.nickname} 님의 요청을 거절했어요. 알림은 가지 않고, 보기 링크로는 계속 볼 수 있어요.`,
      });
      // 누른 단추가 사라져서 키보드의 위치를 옮긴다
      box.current?.focus();
      if (action === 'approve') onApproved();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 403 || status === 404 || status === 409) {
        // 다른 창에서 답했거나 요청한 사람이 탈퇴했다
        await load().catch(() => {});
        setMessage({ text: '그사이 바뀐 것이 있어서 요청을 새로 불러왔어요. 다시 확인해 주세요.', error: true });
      } else setMessage({ text: '저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
    }
    busy.current = false;
  };

  if (!list.length && !message) return null;
  return (
    <section ref={box} className={styles.requests} aria-label="편집 요청" tabIndex={-1}>
      {list.length > 0 && (
        <>
          <h2>편집 요청 {list.length}</h2>
          <p>승인하면 일행이 되어 일정을 함께 수정하고, 정산과 공유 메모도 볼 수 있어요.</p>
          <ul>
            {list.map((r) => (
              <li key={r.id}>
                <span>
                  <strong>{withTag(r.nickname, r.tag)}</strong>
                  <small>{ago(r.requestedAt)}</small>
                </span>
                <Button look="ink" aria-label={`${withTag(r.nickname, r.tag)} 님 승인`} onClick={() => answer(r, 'approve')}>
                  승인
                </Button>
                <Button aria-label={`${withTag(r.nickname, r.tag)} 님 거절`} onClick={() => answer(r, 'reject')}>
                  거절
                </Button>
              </li>
            ))}
          </ul>
        </>
      )}
      {message && (
        <p role={message.error ? 'alert' : 'status'} className={message.error ? styles.error : undefined}>
          {message.text}
        </p>
      )}
    </section>
  );
}
