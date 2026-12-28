import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { useNavigate } from 'react-router';
import { api, ApiError } from './api';
import type { Me } from './api';
import LoginDialog from './components/LoginDialog';

type Auth = {
  /** 아직 모르면 undefined, 로그인하지 않았으면 null */
  me: Me | null | undefined;
  /** 서버에서 다시 읽는다 */
  reload: () => Promise<Me | null>;
  /** 로그인 창을 연다. 로그인이 필요한 단추에서 부른다. savePlaceId는 로그인하고 돌아오면 저장할 장소다 */
  openLogin: (error?: string, savePlaceId?: number) => void;
  logout: () => Promise<void>;
};

const AuthContext = createContext<Auth | null>(null);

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

const RETURN_TO = 'returnTo';
const SAVE_PLACE = 'savePlace';

// 로그인 회사에 다녀오면 화면이 새로 열리므로 보던 주소와 저장하려던 장소를 이 탭에 적어 둔다.
// 저장이 아닌 일로 로그인하면 전에 적어 둔 장소를 지운다. 누른 적 없는 때에 저장되지 않게 한다
export function rememberPage(savePlaceId?: number) {
  sessionStorage.setItem(RETURN_TO, location.pathname + location.search);
  if (savePlaceId) sessionStorage.setItem(SAVE_PLACE, String(savePlaceId));
  else sessionStorage.removeItem(SAVE_PLACE);
}

export function takeSavePlace(): number | undefined {
  const id = Number(sessionStorage.getItem(SAVE_PLACE));
  sessionStorage.removeItem(SAVE_PLACE);
  return id || undefined;
}

// 우리 사이트 안의 주소만 쓴다. //다른사이트.com 이나 /\다른사이트.com 은 밖으로 나가는 주소다
export function takeReturnTo() {
  const to = sessionStorage.getItem(RETURN_TO) ?? '/';
  sessionStorage.removeItem(RETURN_TO);
  return /^\/(?![/\\])/.test(to) ? to : '/';
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>();
  const [login, setLogin] = useState<{ error?: string; savePlaceId?: number }>();

  const reload = useCallback(async () => {
    const user = await api<Me>('/api/me').catch((e) => {
      if (e instanceof ApiError && e.status === 401) return null;
      throw e;
    });
    setMe(user);
    return user;
  }, []);

  // 서버에 닿지 않아도 보는 화면은 쓸 수 있게 로그인하지 않은 것으로 둔다
  useEffect(() => {
    reload().catch(() => setMe(null));
  }, [reload]);

  const auth = useMemo<Auth>(
    () => ({
      me,
      reload,
      openLogin: (error, savePlaceId) => setLogin({ error, savePlaceId }),
      logout: async () => {
        await api('/api/logout', 'POST');
        setMe(null);
      },
    }),
    [me, reload],
  );

  return (
    <AuthContext value={auth}>
      {children}
      {login && <LoginDialog {...login} onClose={() => setLogin(undefined)} />}
    </AuthContext>
  );
}
