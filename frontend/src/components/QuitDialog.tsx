import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';

// 회원 탈퇴를 한 번 더 묻는 창
export default function QuitDialog({ onClose }: { onClose: () => void }) {
  const { reload } = useAuth();
  const navigate = useNavigate();
  const ref = useRef<HTMLDialogElement>(null);
  const [sending, setSending] = useState(false);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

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
    <dialog ref={ref} className="dlg" role="alertdialog" aria-labelledby="quit-title" aria-describedby="quit-text" onClose={onClose}>
      <h2 id="quit-title" className="h2" style={{ marginBottom: '14px', fontSize: '23px' }}>
        정말 떠나시나요?
      </h2>
      <p id="quit-text" className="sub">
        리뷰와 사진, 기록, 저장한 곳, 친구, 혼자 쓰던 여행이 지워지고 되돌릴 수 없어요. 함께 쓴 정산과 메모에는 ‘탈퇴한
        일행’으로 남아요.
      </p>
      {failed && (
        <p role="alert" className="bad" style={{ marginTop: '14px' }}>
          탈퇴하지 못했어요. 잠시 뒤에 다시 눌러 주세요.
        </p>
      )}
      <div style={{ marginTop: '20px', display: 'flex', gap: '8px' }}>
        <button type="button" className="btn pri" style={{ flex: '1' }} onClick={() => ref.current?.close()}>
          계속 쓰기
        </button>
        <button type="button" className="btn sec2" style={{ flex: '1' }} disabled={sending} onClick={quit}>
          탈퇴하기
        </button>
      </div>
    </dialog>
  );
}
