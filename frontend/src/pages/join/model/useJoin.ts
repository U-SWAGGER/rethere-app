import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router';
import { forgetChannel, savedChannel, takeReturnTo, useAuth } from '@/entities/user';
import { useMapConsent } from '@/features/show-map';
import { api, ApiError } from '@/shared/api';
import type { Me } from '@/shared/api';
import { agreeAll, allAgreed, canJoin } from './agreements';
import type { Agreement } from './agreements';

/** 가입. 약관에 동의한 다음 이름을 적는다 */
export function useJoin() {
  const navigate = useNavigate();
  const { reload, openLogin } = useAuth();
  const { choose } = useMapConsent();
  const [me, setMe] = useState<Me>();
  const [failed, setFailed] = useState(false);
  const [tries, setTries] = useState(0);
  const [agreed, setAgreed] = useState(agreeAll(false));
  const [naming, setNaming] = useState(false);
  const [name, setName] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  // 화면을 열 때 한 번 확인한다. 이미 가입했거나 로그인하지 않았으면 첫 화면으로 간다
  useEffect(() => {
    let old = false;
    setFailed(false);
    reload().then(
      (user) => {
        if (old) return;
        if (user && !user.joined) return setMe(user);
        navigate('/', { replace: true });
        if (!user) openLogin();
      },
      () => !old && setFailed(true),
    );
    return () => {
      old = true;
    };
  }, [tries]);

  const save = async () => {
    if (!name.trim()) return setError('이름을 적어 주세요.');
    setSaving(true);
    try {
      const { map, news, ...sent } = agreed;
      // 이용 기록 분석에 동의했을 때만 들어온 채널을 보낸다. 서버도 동의를 다시 본다 (#266)
      await api('/api/signup', 'POST', { nickname: name, ...sent, channel: agreed.usage ? savedChannel() : undefined });
      forgetChannel();
      if (map) {
        choose('yes');
        // 계정에 남기지 못해도 가입은 끝났다. 다른 기기에서는 지도를 열 때 다시 묻는다
        await api('/api/me/map-consent', 'PUT').catch(() => {});
      }
      // 남기지 못하면 소식이 가지 않을 뿐이다. 내 정보에서 다시 켤 수 있다
      if (news) await api('/api/me/notification-settings', 'PATCH', { news }).catch(() => {});
      // 이름을 머리말에 보여주려고 다시 읽는다. 실패해도 가입은 끝났으므로 넘어간다
      await reload().catch(() => {});
      navigate(takeReturnTo(), { replace: true });
    } catch (e) {
      setSaving(false);
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 409) navigate('/', { replace: true });
      else if (status === 400) setError('쓸 수 없는 이름이에요. 다른 이름을 적어 주세요.');
      else setError('가입하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
  };

  const all = allAgreed(agreed);
  const ready = canJoin(agreed);
  return {
    me,
    failed,
    retry: () => setTries((n) => n + 1),
    agreed,
    all,
    ready,
    toggle: (key: Agreement) => setAgreed({ ...agreed, [key]: !agreed[key] }),
    toggleAll: () => setAgreed(agreeAll(!all)),
    naming,
    next: () => ready && setNaming(true),
    back: () => {
      setNaming(false);
      setError('');
    },
    name,
    type: (next: string) => {
      setName(next);
      setError('');
    },
    error,
    saving,
    save,
  };
}
