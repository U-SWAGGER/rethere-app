import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';
import CopyLink from './CopyLink';

type Props = { tripId: number; onImage: () => void; onInvite: () => void; onClose: () => void };

// 만든 사람이 보기 링크를 보내는 창
export default function ShareTrip({ tripId, onImage, onInvite, onClose }: Props) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const [key, setKey] = useState<string>();
  const [error, setError] = useState('');

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  // 이미 만든 링크가 있으면 같은 것이 온다
  useEffect(() => {
    let open = true;
    api<{ key: string }>(`/api/trips/${tripId}/share`, 'POST').then(
      (link) => open && setKey(link.key),
      (e) => {
        if (!open) return;
        if (e instanceof ApiError && e.status === 401) {
          ref.current?.close();
          openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
        } else setError('링크를 만들지 못했어요. 창을 닫고 다시 열어 주세요.');
      },
    );
    return () => {
      open = false;
    };
  }, [tripId, openLogin]);

  return (
    <dialog ref={ref} className="dlg" aria-label="여행 공유" onClose={onClose}>
      <div style={{ marginBottom: '14px', display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
        <h2 className="h2" style={{ fontSize: '23px' }}>
          여행 공유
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
      <strong style={{ display: 'block', fontWeight: '600' }}>보기 링크</strong>
      <p className="cap" style={{ margin: '2px 0 12px' }}>
        링크를 받은 사람은 누구나 일정을 볼 수 있고, 보낸 뒤에는 끌 수 없어요. 장소에 적은 메모도 보여요. 숙소, 정산, 공유 메모는 보이지 않아요.
      </p>
      <CopyLink label="보기 링크" path={key && `/shared/${key}`} />
      {error && (
        <p role="alert" className="bad">
          {error}
        </p>
      )}
      {key && (
        <Link to={`/shared/${key}`} className="txt" style={{ marginTop: '6px', fontSize: '15px' }}>
          받은 사람에게 보이는 화면
        </Link>
      )}
      <div className="lrow" style={{ marginTop: '10px', borderTop: '1px solid var(--line)' }}>
        <span style={{ flex: '1' }}>링크 대신 그림으로 보내기</span>
        <button
          type="button"
          className="btn sec2"
          style={{ minHeight: '44px', padding: '0 16px', fontSize: '15px' }}
          onClick={onImage}
        >
          이미지로 저장
        </button>
      </div>
      <div className="lrow" style={{ borderBottom: '0' }}>
        <span style={{ flex: '1' }}>함께 수정할 사람 부르기</span>
        <button
          type="button"
          className="btn sec2"
          style={{ minHeight: '44px', padding: '0 16px', fontSize: '15px' }}
          onClick={onInvite}
        >
          일행 초대
        </button>
      </div>
    </dialog>
  );
}
