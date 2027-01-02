import { useRef } from 'react';
import { rememberPage } from '@/entities/user';
import { Dialog } from '@/shared/ui';
import googleG from './google-g.png';
import styles from './LoginDialog.module.css';
import naverLogin from './naver-login.png';

type Props = { error?: string; savePlaceId?: number; why?: string; onClose: () => void };

// 로그인 창. 화면 전체가 아니라 창으로 둔 까닭은 docs/23 7.3에 있다
export function LoginDialog({ error, savePlaceId, why, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  const remember = () => rememberPage(savePlaceId);

  return (
    <Dialog
      ref={ref}
      title={why ? `${why} 로그인해 주세요` : '로그인해 주세요'}
      sub="찾고 보는 것은 로그인 없이 할 수 있어요. 리뷰, 일정, 저장에만 필요해요."
      onClose={onClose}
    >
      {error && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
      <div className={styles.companies}>
        {/* 색, 심볼, 문구는 각 회사의 규칙이라 우리 색으로 바꾸지 않는다 */}
        <a data-company="kakao" href="/api/login/kakao" onClick={remember}>
          <svg width="18" height="18" viewBox="0 0 18 18" fill="#000" aria-hidden="true">
            <path d="M9 .6C4.029.6 0 3.713 0 7.552c0 2.388 1.558 4.493 3.932 5.745l-.999 3.648c-.088.322.28.579.563.392l4.377-2.889c.37.036.745.057 1.127.057 4.97 0 9-3.114 9-6.953S13.97.6 9 .6" />
          </svg>
          카카오 로그인
        </a>
        <a data-company="naver" href="/api/login/naver" onClick={remember}>
          <img src={naverLogin} width="210" height="48" alt="네이버 로그인" />
        </a>
        <a data-company="google" href="/api/login/google" onClick={remember}>
          <img src={googleG} width="18" height="18" alt="" />
          Google 계정으로 로그인
        </a>
      </div>
      <p className={styles.first}>처음 오셨으면 로그인한 뒤에 이름을 정하고 가입해요.</p>
    </Dialog>
  );
}
