import { useEffect, useState } from 'react';
import { api, ApiError } from '../api';
import type { NotificationChange, NotificationSettings as Settings } from '../api';
import { useAuth } from '../auth';

const PATH = '/api/me/notification-settings';
const ITEMS: [keyof NotificationChange, string, string][] = [
  ['reviewRequest', '다녀온 다음 날', '오후 1시에 리뷰를 쓸 곳을 모아 알려 드려요'],
  ['tripEdited', '일행이 일정을 고쳤을 때', '누가 어느 여행을 고쳤는지 알려 드려요'],
  ['news', '새 소식 (광고)', '새 작품이나 이벤트 소식을 보내 드려요. 동의하고 2년이 지나면 저절로 꺼져요'],
];
const day = (at: string | Date) => new Date(at).toLocaleDateString('ko-KR', { dateStyle: 'long' });

// 내 정보의 알림 설정
export default function NotificationSettings() {
  const { openLogin } = useAuth();
  const [settings, setSettings] = useState<Settings>();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string>();
  const [message, setMessage] = useState<string>();

  useEffect(() => {
    api<Settings>(PATH).then(setSettings, () =>
      setError('알림 설정을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'),
    );
  }, []);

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
      if (news === false) setMessage(`${day(now)}에 새 소식 받기를 껐어요. U-SWAGGER 팀이 더 보내지 않아요.`);
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setError('바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <section>
      <h2 className="h2" style={{ fontSize: '23px' }}>
        알림
      </h2>
      {settings &&
        ITEMS.map(([key, title, note]) => {
          const on = key === 'news' ? !!settings.newsAgreedAt : settings[key];
          return (
            <div key={key} className="mer" style={{ minHeight: '76px' }}>
              <span style={{ flex: '1', minWidth: '0' }}>
                <strong style={{ display: 'block', fontWeight: '600' }}>{title}</strong>
                <span id={`${key}-note`} className="cap">
                  {note}
                  {key === 'news' && settings.newsAgreedAt && ` · ${day(settings.newsAgreedAt)}에 동의`}
                </span>
              </span>
              <button
                type="button"
                className="swt"
                role="switch"
                aria-checked={on}
                aria-label={`${title} 알림`}
                aria-describedby={`${key}-note`}
                aria-disabled={saving}
                onClick={() => !saving && change({ [key]: !on })}
              >
                <i />
              </button>
            </div>
          );
        })}
      {message && (
        <p role="status" className="sub" style={{ fontSize: '15px' }}>
          {message}
        </p>
      )}
      {error && (
        <p role="alert" className="bad">
          {error}
        </p>
      )}
    </section>
  );
}
