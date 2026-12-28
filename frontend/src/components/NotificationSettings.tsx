import { useEffect, useState } from 'react';
import { api, ApiError } from '../api';
import type { NotificationSettings as Settings } from '../api';
import { useAuth } from '../auth';

const PATH = '/api/me/notification-settings';
const ITEMS: [keyof Settings, string, string][] = [
  ['reviewRequest', '다녀온 다음 날', '오후 1시에 리뷰를 쓸 곳을 모아 알려 드려요'],
  ['tripEdited', '일행이 일정을 고쳤을 때', '누가 어느 여행을 고쳤는지 알려 드려요'],
];

// 내 정보의 알림 설정
export default function NotificationSettings() {
  const { openLogin } = useAuth();
  const [settings, setSettings] = useState<Settings>();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string>();

  useEffect(() => {
    api<Settings>(PATH).then(setSettings, () =>
      setError('알림 설정을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'),
    );
  }, []);

  const change = async (next: Partial<Settings>) => {
    setSaving(true);
    setError(undefined);
    try {
      await api(PATH, 'PATCH', next);
      setSettings((old) => old && { ...old, ...next });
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
        ITEMS.map(([key, title, note]) => (
          <div key={key} className="mer" style={{ minHeight: '76px' }}>
            <span style={{ flex: '1', minWidth: '0' }}>
              <strong style={{ display: 'block', fontWeight: '600' }}>{title}</strong>
              <span id={`${key}-note`} className="cap">
                {note}
              </span>
            </span>
            <button
              type="button"
              className="swt"
              role="switch"
              aria-checked={settings[key]}
              aria-label={`${title} 알림`}
              aria-describedby={`${key}-note`}
              aria-disabled={saving}
              onClick={() => !saving && change({ [key]: !settings[key] })}
            >
              <i />
            </button>
          </div>
        ))}
      {error && (
        <p role="alert" className="bad">
          {error}
        </p>
      )}
    </section>
  );
}
