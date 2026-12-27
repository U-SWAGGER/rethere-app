import { useState } from 'react';
import type { FormEvent } from 'react';
import { api, ApiError } from '../api';
import type { AdminPlace } from '../api';
import { useAuth } from '../auth';
import { LEVELS } from '../placeLabels';
import AskDialog from './AskDialog';

type Visibility = AdminPlace['locationVisibility'];

// 운영: 위치 공개 바꾸기. 숨기면 좌표와 주소가 지워져서, 저장하기 전에 한 번 더 묻는다
export default function LocationForm({ place, onSaved }: { place: AdminPlace; onSaved: (saved: AdminPlace) => void }) {
  const { openLogin } = useAuth();
  const now = place.locationVisibility;
  const [level, setLevel] = useState(now);
  // 정확한 주소를 미리 채우면 그대로 저장하기 쉽다. 이미 동 이름까지인 것만 채운다
  const [area, setArea] = useState(now === 'AREA_ONLY' ? (place.address ?? '') : '');
  const [notice, setNotice] = useState(place.notice ?? '');
  const [asking, setAsking] = useState(false);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();

  const changed =
    level !== now ||
    (level !== 'EXACT' && notice.trim() !== (place.notice ?? '')) ||
    (level === 'AREA_ONLY' && area.trim() !== (place.address ?? ''));

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (level === 'AREA_ONLY' && !area.trim()) return setMessage({ text: '동 이름까지의 주소를 적어 주세요.', error: true });
    setMessage(undefined);
    // 이미 숨긴 곳의 동 이름이나 안내를 고칠 때는 지울 좌표가 없어서 묻지 않는다. 안내가 비면 장소가 사라지므로 묻는다
    if (now !== 'EXACT' && level !== 'EXACT' && notice.trim()) save();
    else setAsking(true);
  };

  const save = async () => {
    setAsking(false);
    setSaving(true);
    try {
      const body = { visibility: level, address: level === 'AREA_ONLY' ? area : null, notice };
      const saved = await api<AdminPlace>(`/api/admin/places/${place.id}/location`, 'PUT', body);
      onSaved(saved);
      setArea(saved.locationVisibility === 'AREA_ONLY' ? (saved.address ?? '') : '');
      setNotice(saved.notice ?? '');
      setMessage({ text: '위치 공개를 바꿨어요.' });
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400)
        setMessage({ text: '주소는 시·군·구와 동 이름만 적어 주세요. 도로, 번지, 건물 이름은 넣을 수 없어요.', error: true });
      else setMessage({ text: '바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="adl" onSubmit={submit} noValidate>
      <h3 className="h3" id="location-title">
        위치 공개
      </h3>
      <div className="chips" role="group" aria-labelledby="location-title" style={{ marginTop: '12px' }}>
        {(Object.keys(LEVELS) as Visibility[]).map((v) => (
          <button
            key={v}
            type="button"
            className="chip"
            aria-pressed={level === v}
            onClick={() => {
              setLevel(v);
              setMessage(undefined);
            }}
          >
            {LEVELS[v]}
          </button>
        ))}
      </div>
      {level !== 'EXACT' && (
        <div className="xop" style={{ marginTop: '16px', gap: '16px 12px' }}>
          {level === 'AREA_ONLY' && (
            <div>
              <label className="lab" htmlFor="location-area">
                동 이름까지의 주소
              </label>
              <input
                id="location-area"
                className="fld"
                autoComplete="off"
                maxLength={300}
                value={area}
                onChange={(e) => setArea(e.target.value)}
              />
            </div>
          )}
          <div className={level === 'HIDDEN' ? 'w' : undefined}>
            <label className="lab" htmlFor="location-notice">
              안내
            </label>
            <input
              id="location-notice"
              className="fld"
              autoComplete="off"
              maxLength={300}
              aria-describedby="location-help"
              value={notice}
              onChange={(e) => setNotice(e.target.value)}
            />
          </div>
          <p id="location-help" className="cap w">
            안내는 모두에게 보여요. 위치를 짐작할 단서를 넣지 마세요. 비워 두면 장소 전체가 화면에서 사라져요.
          </p>
        </div>
      )}
      {message && (
        <p role={message.error ? 'alert' : 'status'} className={message.error ? 'bad' : 'sub'} style={{ marginTop: '14px' }}>
          {message.text}
        </p>
      )}
      <div className="ada">
        <button className="btn sec2" type="submit" disabled={saving || !changed}>
          위치 공개 바꾸기
        </button>
      </div>
      {asking && (
        <AskDialog
          title={level === 'EXACT' ? '위치를 모두에게 공개할까요?' : '위치를 숨길까요?'}
          text={
            level === 'EXACT'
              ? `‘${place.name}’의 별칭, 장면, 출처가 다시 보여요. 지운 주소와 좌표는 돌아오지 않아서 주소를 새로 적어야 하고, 좌표가 없는 동안 지도에 핀이 없어요.`
              : `‘${place.name}’의 좌표와 자세한 주소가 바뀐 기록에서도 지워지고 되돌릴 수 없어요.${notice.trim() ? '' : ' 안내가 비어 있어서 장소도 화면에서 사라져요.'}`
          }
          yes={level === 'EXACT' ? '공개하기' : '숨기기'}
          onYes={save}
          onClose={() => setAsking(false)}
        />
      )}
    </form>
  );
}
