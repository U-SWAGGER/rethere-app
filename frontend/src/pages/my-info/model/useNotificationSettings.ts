import { useEffect, useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { NotificationChange, NotificationSettings } from '@/shared/api';

const PATH = '/api/me/notification-settings';

export const longDay = (at: string | Date) => new Date(at).toLocaleDateString('ko-KR', { dateStyle: 'long' });

/** 알림 설정을 읽고 바꾼다 */
export function useNotificationSettings() {
  const { openLogin } = useAuth();
  const [settings, setSettings] = useState<NotificationSettings>();
  const [failed, setFailed] = useState(false);
  const [tries, setTries] = useState(0);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string>();
  const [message, setMessage] = useState<string>();

  useEffect(() => {
    let old = false;
    setFailed(false);
    api<NotificationSettings>(PATH).then(
      (found) => !old && setSettings(found),
      () => !old && setFailed(true),
    );
    return () => {
      old = true;
    };
  }, [tries]);

  const change = async ({ news, ...rest }: NotificationChange) => {
    setSaving(true);
    setError(undefined);
    setMessage(undefined);
    try {
      await api(PATH, 'PATCH', { news, ...rest });
      const now = new Date();
      setSettings(
        (old) => old && { ...old, ...rest, ...(news !== undefined && { newsAgreedAt: news ? now.toISOString() : null }) },
      );
      // 동의하거나 거둔 결과를 날짜와 함께 알린다 (정보통신망법 제50조 7항)
      if (news === false) setMessage(`${longDay(now)}에 새 소식 받기를 껐어요. U-SWAGGER 팀이 더 보내지 않아요.`);
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setError('바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    } finally {
      setSaving(false);
    }
  };

  return { settings, failed, retry: () => setTries((n) => n + 1), saving, error, message, change };
}
