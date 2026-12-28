import { useEffect, useRef } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { takeReturnTo, takeSavePlace, useAuth } from '../auth';

// 로그인 회사에서 돌아오면 서버가 늘 여기로 보낸다. 가입을 끝냈으면 보던 화면으로, 아니면 가입으로 간다
export default function LoginDone() {
  const { reload, openLogin } = useAuth();
  const navigate = useNavigate();
  const failed = useSearchParams()[0].get('failed'); // 실패하지 않았으면 null
  const done = useRef(false);

  useEffect(() => {
    if (done.current) return;
    done.current = true;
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
  }, [failed, navigate, openLogin, reload]);

  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>로그인 | Re:There</title>
      <meta name="robots" content="noindex" />
      <p className="sub">로그인하고 있어요.</p>
    </section>
  );
}
