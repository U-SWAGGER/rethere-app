import { createContext, useContext, useEffect } from 'react';
import { useNavigate } from 'react-router';
import type { Me } from '@/shared/api';

export type Auth = {
  /** 아직 모르면 undefined, 로그인하지 않았으면 null */
  me: Me | null | undefined;
  /** 서버에서 다시 읽는다 */
  reload: () => Promise<Me | null>;
  /** 로그인 창을 연다. 로그인이 필요한 단추에서 부른다. savePlaceId는 로그인하고 돌아오면 저장할 장소, why는 창의 제목 앞에 붙는 "여행에 담으려면" 같은 말이다 */
  openLogin: (error?: string, savePlaceId?: number, why?: string) => void;
  logout: () => Promise<void>;
};

// 값은 AuthProvider가 넣는다. 로그인 창을 함께 그려야 해서 여기에 두지 않는다
export const AuthContext = createContext<Auth | null>(null);

export function useAuth() {
  return useContext(AuthContext)!;
}

// 가입한 사람만 보는 화면에서 쓴다. 로그인하지 않았으면 첫 화면에서 로그인 창을 열고, 가입을 끝내지 않았으면 가입으로 보낸다
export function useMember() {
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  useEffect(() => {
    if (me === null) {
      navigate('/', { replace: true });
      openLogin();
    } else if (me && !me.joined) navigate('/join', { replace: true });
    // 화면을 열어 로그인했는지 알게 됐을 때만 본다. 로그아웃은 단추가 직접 옮긴다
  }, [me === undefined]);
  return me?.joined ? me : null;
}

/** 가입한 사람만 하는 일을 단추에 건다. 로그인하지 않았으면 로그인 창을, 가입을 끝내지 않았으면 가입 화면을 연다. why는 openLogin과 같다 */
export function useAsMember() {
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  return (run: () => void, why: string) => {
    if (me?.joined) run();
    else if (me) navigate('/join');
    else openLogin(undefined, undefined, why);
  };
}
