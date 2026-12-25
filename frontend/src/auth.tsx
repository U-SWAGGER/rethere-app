import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { api, ApiError } from './api';
import type { Me } from './api';
import LoginDialog from './components/LoginDialog';

type Auth = {
  /** 아직 모르면 undefined, 로그인하지 않았으면 null */
  me: Me | null | undefined;
  /** 서버에서 다시 읽는다 */
  reload: () => Promise<Me | null>;
  /** 로그인 창을 연다. 로그인이 필요한 단추에서 부른다 */
  openLogin: (error?: string) => void;
  logout: () => Promise<void>;
};

const AuthContext = createContext<Auth | null>(null);

export function useAuth() {
  return useContext(AuthContext)!;
}

const RETURN_TO = 'returnTo';

// 카카오에 다녀오면 화면이 새로 열리므로 보던 주소를 이 탭에 적어 둔다
export function rememberPage() {
  sessionStorage.setItem(RETURN_TO, location.pathname + location.search);
}

// 우리 사이트 안의 주소만 쓴다. //다른사이트.com 이나 /\다른사이트.com 은 밖으로 나가는 주소다
export function takeReturnTo() {
  const to = sessionStorage.getItem(RETURN_TO) ?? '/';
  sessionStorage.removeItem(RETURN_TO);
  return /^\/(?![/\\])/.test(to) ? to : '/';
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>();
  const [login, setLogin] = useState<{ error?: string }>();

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
      openLogin: (error) => setLogin({ error }),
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
      {login && <LoginDialog error={login.error} onClose={() => setLogin(undefined)} />}
    </AuthContext>
  );
}
