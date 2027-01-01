import { useEffect, useRef } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { takeReturnTo, takeSavePlace, useAuth } from '@/entities/user';

/** 로그인 회사에서 돌아온 사람을 보던 화면이나 가입으로 보낸다. 정지된 계정이면 보내지 않고 알려 준다 */
export function useLoginDone() {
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
  return { blocked, account: params.get('account')?.match(/^\d{1,10}$/)?.[0] };
}
