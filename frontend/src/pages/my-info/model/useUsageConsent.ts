import { useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';

/** 이용 기록 분석(#199). 켜고 끄는 것이 곧 동의하고 거두는 것이다 */
export function useUsageConsent() {
  const { me, reload, openLogin } = useAuth();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string>();
  const on = !!me?.usageConsent;

  const change = async () => {
    setSaving(true);
    setError(undefined);
    try {
      await api('/api/me/usage-consent', on ? 'DELETE' : 'PUT');
      await reload();
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setError('바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    } finally {
      setSaving(false);
    }
  };

  return { on, saving, error, change };
}
