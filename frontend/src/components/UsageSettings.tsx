import { useState } from 'react';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';

// 내 정보의 이용 기록 분석(#199). 켜고 끄는 것이 곧 동의하고 거두는 것이다
export default function UsageSettings() {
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

  return (
    <section>
      <h2 className="h2" style={{ fontSize: '23px' }}>
        이용 기록
      </h2>
      <div className="mer" style={{ minHeight: '76px' }}>
        <span style={{ flex: '1', minWidth: '0' }}>
          <strong style={{ display: 'block', fontWeight: '600' }}>이용 기록 분석</strong>
          <span id="usage-note" className="cap">
            어느 화면을 몇 번 열었는지 수만 세서 서비스를 고치는 데 써요. 누가 봤는지는 남기지 않고 90일 뒤에 지워요
          </span>
        </span>
        <button
          type="button"
          className="swt"
          role="switch"
          aria-checked={on}
          aria-label="이용 기록 분석"
          aria-describedby="usage-note"
          aria-disabled={saving}
          onClick={() => !saving && change()}
        >
          <i />
        </button>
      </div>
      {error && (
        <p role="alert" className="bad">
          {error}
        </p>
      )}
    </section>
  );
}
