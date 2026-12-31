import { useCallback, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { AuthContext } from '@/entities/user';
import type { Auth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Me } from '@/shared/api';
import LoginDialog from './components/LoginDialog';

// 옛 화면이 쓰는 자리. 새 코드는 '@/entities/user'에서 바로 가져온다
export { rememberPage, takeReturnTo, takeSavePlace, useAuth, useMember } from '@/entities/user';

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
