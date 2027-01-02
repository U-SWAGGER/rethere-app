import { ButtonLink } from '@/shared/ui';
import { useLoginDone } from '../model/useLoginDone';
import styles from './LoginDone.module.css';

// 로그인 회사에서 돌아오면 서버가 늘 여기로 보낸다. 정지된 계정이 아니면 곧 다른 화면으로 간다
export function LoginDone() {
  const { blocked, account } = useLoginDone();

  return (
    <div className={styles.page}>
      <title>{blocked ? '이용이 정지된 계정 | Re:There' : '로그인 | Re:There'}</title>
      <meta name="robots" content="noindex" />
      {blocked ? (
        <>
          <h1>이용이 정지된 계정이에요</h1>
          <p>
            약관을 어긴 일이 되풀이되어 로그인할 수 없어요. 까닭이 궁금하거나 다시 쓰고 싶으면 고객센터로 문의해 주세요.
            운영자가 확인하고 풀어 드릴 수 있어요.
          </p>
          {account && (
            <p>
              문의할 때 계정 번호 <strong>{account}</strong>을 함께 적어 주세요.
            </p>
          )}
          <div className={styles.links}>
            <ButtonLink look="ink" to="/help">
              고객센터
            </ButtonLink>
            <ButtonLink to="/">첫 화면으로</ButtonLink>
          </div>
        </>
      ) : (
        <p role="status">로그인하고 있어요.</p>
      )}
    </div>
  );
}
