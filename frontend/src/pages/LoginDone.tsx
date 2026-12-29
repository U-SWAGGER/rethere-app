import { useEffect, useRef } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { takeReturnTo, takeSavePlace, useAuth } from '../auth';

// 로그인 회사에서 돌아오면 서버가 늘 여기로 보낸다. 가입을 끝냈으면 보던 화면으로, 아니면 가입으로 간다
export default function LoginDone() {
  const { reload, openLogin } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const failed = params.get('failed'); // 실패하지 않았으면 null
  const blocked = failed === 'blocked';
  const done = useRef(false);

  useEffect(() => {
    if (done.current) return;
    done.current = true;
    // 다음에 로그인할 때 쓰지 않게 비운다
    if (blocked) {
      takeReturnTo();
      takeSavePlace();
      return;
    }
    const fail = () => {
      navigate(takeReturnTo(), { replace: true });
      // 다시 로그인하면 저장하려던 장소를 이어서 저장한다
      openLogin(
        failed === 'cancelled' ? '로그인을 취소했어요.' : '로그인하지 못했어요. 다시 눌러 주세요.',
        takeSavePlace(),
      );
    };
    if (failed !== null) return fail();
    reload().then((me) => {
      if (!me) fail();
      // 보던 주소는 가입을 끝낸 뒤에 쓰게 남겨 둔다
      else navigate(me.joined ? takeReturnTo() : '/join', { replace: true });
    }, fail);
  }, [failed, blocked, navigate, openLogin, reload]);

  // 주소에 적힌 값이라 숫자만 보여준다
  const account = params.get('account')?.match(/^\d{1,10}$/)?.[0];
  if (blocked)
    return (
      <section className="wrap" style={{ paddingTop: '48px' }}>
        <title>이용이 정지된 계정 | Re:There</title>
        <meta name="robots" content="noindex" />
        <h1 className="h1">이용이 정지된 계정이에요</h1>
        <p className="sub" style={{ margin: '10px 0 24px' }}>
          약관을 어긴 일이 되풀이되어 로그인할 수 없어요. 까닭이 궁금하거나 다시 쓰고 싶으면 고객센터로 문의해 주세요.
          운영자가 확인하고 풀어 드릴 수 있어요.
          {account && (
            <>
              <br />
              문의할 때 계정 번호 <strong>{account}</strong>을 함께 적어 주세요.
            </>
          )}
        </p>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
          <Link to="/help" className="btn pri">
            고객센터
          </Link>
          <Link to="/" className="btn sec2">
            첫 화면으로
          </Link>
        </div>
      </section>
    );

  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>로그인 | Re:There</title>
      <meta name="robots" content="noindex" />
      <p className="sub">로그인하고 있어요.</p>
    </section>
  );
}
