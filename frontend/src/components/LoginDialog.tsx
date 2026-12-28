import { useEffect, useRef } from 'react';
import googleG from '../assets/google-g.png';
import naverLogin from '../assets/naver-login.png';
import { rememberPage } from '../auth';

type Props = { error?: string; savePlaceId?: number; onClose: () => void };

// 로그인 창
export default function LoginDialog({ error, savePlaceId, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  return (
    <dialog ref={ref} className="dlg" aria-label="로그인" onClose={onClose}>
      <div
        style={{
          marginBottom: '12px',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'flex-start',
          gap: '12px',
        }}
      >
        <h2 className="h2" style={{ fontSize: '23px' }}>
          다녀온 곳을 남기려면
          <br />
          로그인해 주세요
        </h2>
        <button
          type="button"
          className="ib"
          style={{ flex: 'none', margin: '-6px -8px 0 0' }}
          onClick={() => ref.current?.close()}
          aria-label="닫기"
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
      <p className="sub">찾고 보는 것은 로그인 없이 할 수 있어요. 리뷰, 일정, 저장에만 필요해요.</p>
      {error && (
        <p role="alert" style={{ marginTop: '14px', fontWeight: '600', color: '#ad2a1d' }}>
          {error}
        </p>
      )}
      <div style={{ marginTop: '20px', display: 'grid', gap: '8px' }}>
        {/* 색, 심볼, 문구는 각 회사의 규칙이라 우리 색으로 바꾸지 않는다 */}
        <a className="lgb" data-w="kakao" href="/api/login/kakao" onClick={() => rememberPage(savePlaceId)}>
          <svg width="18" height="18" viewBox="0 0 18 18" fill="#000" aria-hidden="true">
            <path d="M9 .6C4.029.6 0 3.713 0 7.552c0 2.388 1.558 4.493 3.932 5.745l-.999 3.648c-.088.322.28.579.563.392l4.377-2.889c.37.036.745.057 1.127.057 4.97 0 9-3.114 9-6.953S13.97.6 9 .6" />
          </svg>
          카카오 로그인
        </a>
        <a className="lgb" data-w="naver" href="/api/login/naver" onClick={() => rememberPage(savePlaceId)}>
          <img src={naverLogin} width="210" height="48" alt="네이버 로그인" />
        </a>
        <a className="lgb" data-w="google" href="/api/login/google" onClick={() => rememberPage(savePlaceId)}>
          <img src={googleG} width="18" height="18" alt="" style={{ objectFit: 'contain' }} />
          Google 계정으로 로그인
        </a>
      </div>
      <p className="cap" style={{ marginTop: '14px' }}>
        처음 오셨으면 로그인한 뒤에 이름을 정하고 가입해요.
      </p>
    </dialog>
  );
}
