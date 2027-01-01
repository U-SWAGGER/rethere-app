import { useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import { Button, Dialog } from '@/shared/ui';
import styles from './MyInfo.module.css';

// 회원 탈퇴를 한 번 더 묻는 창
export default function QuitDialog({ onClose }: { onClose: () => void }) {
  const { reload } = useAuth();
  const navigate = useNavigate();
  const ref = useRef<HTMLDialogElement>(null);
  const [sending, setSending] = useState(false);
  const [failed, setFailed] = useState(false);

  const quit = async () => {
    setSending(true);
    setFailed(false);
    try {
      // 401이면 이미 탈퇴했거나 로그인이 풀린 것이다. 어느 쪽이든 첫 화면으로 간다
      await api('/api/me', 'DELETE').catch((e) => {
        if (!(e instanceof ApiError && e.status === 401)) throw e;
      });
    } catch {
      setSending(false);
      return setFailed(true);
    }
    navigate('/');
    reload().catch(() => {});
  };

  return (
    <Dialog
      ref={ref}
      ask
      title="정말 떠나시나요?"
      sub="리뷰와 사진, 기록, 저장한 곳, 친구, 혼자 쓰던 여행이 지워지고 되돌릴 수 없어요. 함께 쓴 정산과 메모에는 ‘탈퇴한 일행’으로 남아요."
      onClose={onClose}
    >
      {failed && (
        <p role="alert" className={styles.error}>
          탈퇴하지 못했어요. 잠시 뒤에 다시 눌러 주세요.
        </p>
      )}
      <div className={styles.choices}>
        <Button look="ink" onClick={() => ref.current?.close()}>
          계속 쓰기
        </Button>
        <Button disabled={sending} onClick={quit}>
          탈퇴하기
        </Button>
      </div>
    </Dialog>
  );
}
