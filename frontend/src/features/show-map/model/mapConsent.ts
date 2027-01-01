import { useState } from 'react';
import { api } from '@/shared/api';
import { useAuth } from '@/entities/user';

export type MapChoice = 'yes' | 'no';
const KEY = 'mapConsent';

// 이 브라우저에서 고른 것이 먼저고, 고른 적이 없으면 계정에 남긴 동의를 쓴다.
// undefined는 아직 모르는 것이고 null은 물어봐야 하는 것이다
export function mapChoice(saved: string | null, account: boolean | undefined): MapChoice | null | undefined {
  if (saved === 'yes' || saved === 'no') return saved;
  return account === undefined ? undefined : account ? 'yes' : null;
}

// 저장소를 막아 둔 브라우저에서는 새로 열 때마다 다시 묻는다
function read() {
  try {
    return localStorage.getItem(KEY);
  } catch {
    return null;
  }
}

export function useMapConsent() {
  const { me, reload } = useAuth();
  const [saved, setSaved] = useState(read);

  const choose = (choice: MapChoice) => {
    setSaved(choice);
    try {
      localStorage.setItem(KEY, choice);
    } catch {
      // 이번에만 쓴다
    }
    // 한 브라우저를 여럿이 쓸 수 있어서, 로그인한 사람이 직접 눌렀을 때만 계정에 남긴다
    if (choice === 'yes' && me?.joined && !me.mapConsent) {
      api('/api/me/map-consent', 'PUT').then(reload).catch(() => {
        // 이 브라우저에는 남았으므로 지도는 그대로 보여준다
      });
    }
  };

  // 계정에서 지우지 못했으면 예외를 던지고 아무것도 바꾸지 않는다. 다른 기기에서 고른 것은 그 기기에 남는다
  const cancel = async () => {
    const user = me === undefined ? await reload() : me;
    if (user?.joined) await api('/api/me/map-consent', 'DELETE');
    choose('no');
    // 이미 불러온 네이버 지도까지 없앤다
    location.reload();
  };

  return { choice: mapChoice(saved, me === undefined ? undefined : !!me?.mapConsent), choose, cancel };
}
