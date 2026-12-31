import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { useSearchParams } from 'react-router';
import { api, ApiError } from '../api';
import type { AdminPlace, Check } from '../api';
import { useAuth } from '../auth';
import LocationForm from '../components/LocationForm';
import PlaceChanges from '../components/PlaceChanges';
import { CHECKS, STATES } from '../placeLabels';

const noSpace = (text: string) => text.replace(/\s/g, '').toLowerCase();

// 운영: 장소 자료 고치기. 관리자인지는 틀(Admin)에서 본다
export default function AdminPlaces() {
  const [places, setPlaces] = useState<AdminPlace[]>();
  const [failed, setFailed] = useState(false);
  const [query, setQuery] = useState('');
  // 고치기 요청에서 ?place=번호로 온다
  const [params] = useSearchParams();
  const [picked, setPicked] = useState(Number(params.get('place')));
  const [undone, setUndone] = useState(0); // 되돌리면 폼을 새 값으로 다시 그린다

  const load = () => {
    setFailed(false);
    return api<AdminPlace[]>('/api/admin/places').then(setPlaces, () => setFailed(true));
  };
  useEffect(() => {
    load();
  }, []);

  const found = places?.filter((p) => noSpace(p.name).includes(noSpace(query))) ?? [];
  const replace = (saved: AdminPlace) => setPlaces((all) => all?.map((p) => (p.id === saved.id ? saved : p)));
  const place = places?.find((p) => p.id === picked) ?? places?.[0];

  return (
    <>
      <title>장소 자료 | Re:There</title>
      {failed && (
        <div className="empty" role="alert">
          <p className="h3">장소를 불러오지 못했어요</p>
          <button type="button" className="btn sec2" onClick={load}>
            다시 불러오기
          </button>
        </div>
      )}
      {places && (
        <div className="adg">
          <div className="box pks">
            <div style={{ padding: '12px' }}>
              <input
                className="fld"
                aria-label="장소 찾기"
                placeholder="장소 이름"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
              />
            </div>
            {found.length === 0 && (
              <p className="sub" role="status" style={{ padding: '4px 14px 16px' }}>
                그런 이름의 장소가 없어요.
              </p>
            )}
            {found.map((p) => (
              <button key={p.id} type="button" className="pk" aria-pressed={p === place} onClick={() => setPicked(p.id)}>
                <span style={{ flex: '1', minWidth: '0' }}>
                  <strong style={{ display: 'block', fontWeight: '600' }}>{p.name}</strong>
                  <span className="cap">{p.address ?? '주소 없음'}</span>
                </span>
                <span className="cap" style={{ flex: 'none' }}>
                  {/* 위치를 숨겼는데 안내가 없으면 다른 화면에 나오지 않는다 */}
                  {p.hidden ? '숨김' : p.locationVisibility !== 'EXACT' && !p.notice ? '안 보임' : STATES[p.state]}
                </span>
              </button>
            ))}
          </div>
          {place && (
            <div className="box adp">
              <h2 className="h2" style={{ fontSize: '23px', marginBottom: '18px' }}>
                {place.name}
              </h2>
              {/* 아래에서 위치 공개나 동 이름을 바꾸면 새로 그린다. 이 폼에서 주소를 고쳤을 때는 안내가 남게 그대로 둔다 */}
              <PlaceForm
                key={`${place.id} ${undone} ${place.locationVisibility} ${place.locationVisibility === 'EXACT' ? '' : place.address}`}
                place={place}
                onSaved={replace}
              />
              <LocationForm key={place.id} place={place} onSaved={replace} />
              <PlaceChanges key={`changes ${place.id}`} place={place} onUndone={() => load().then(() => setUndone((n) => n + 1))} />
            </div>
          )}
        </div>
      )}
    </>
  );
}

function PlaceForm({ place, onSaved }: { place: AdminPlace; onSaved: (saved: AdminPlace) => void }) {
  const { openLogin } = useAuth();
  const [name, setName] = useState(place.name);
  const [address, setAddress] = useState(place.address ?? '');
  const [state, setState] = useState(place.state);
  const [check, setCheck] = useState(place.check);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();

  // 고친 값만 보낸다. 다른 관리자가 그사이 고친 칸을 옛 값으로 덮지 않는다
  const changes = {
    ...(name.trim() !== place.name && { name }),
    ...(address.trim() !== (place.address ?? '') && { address }),
    ...(state !== place.state && { state }),
    ...(check !== place.check && { check }),
  };

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return setMessage({ text: '장소 이름을 적어 주세요.', error: true });
    setSaving(true);
    setMessage(undefined);
    try {
      const saved = await api<AdminPlace>(`/api/admin/places/${place.id}`, 'PATCH', changes);
      onSaved(saved);
      setName(saved.name);
      setAddress(saved.address ?? '');
      setState(saved.state);
      setCheck(saved.check);
      setMessage({ text: '저장했어요.' });
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setMessage({ text: '쓸 수 없는 값이 있어요. 이름과 주소를 다시 봐 주세요.', error: true });
      else setMessage({ text: '저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
    } finally {
      setSaving(false);
    }
  };

  return (
    <form onSubmit={save} noValidate>
      <div className="xop" style={{ gap: '16px 12px' }}>
        <div>
          <label className="lab" htmlFor="place-name">
            장소 이름
          </label>
          <input
            id="place-name"
            className="fld"
            autoComplete="off"
            maxLength={200}
            value={name}
            onChange={(e) => setName(e.target.value)}
          />
        </div>
        <div>
          <label className="lab" htmlFor="place-address">
            주소
          </label>
          <input
            id="place-address"
            className="fld"
            autoComplete="off"
            maxLength={300}
            disabled={place.locationVisibility !== 'EXACT'}
            aria-describedby="place-address-help"
            value={address}
            onChange={(e) => setAddress(e.target.value)}
          />
        </div>
        <p id="place-address-help" className="cap w">
          {place.locationVisibility === 'EXACT'
            ? '네이버나 카카오 지도에서 복사한 주소는 넣지 않아요. 주소를 고쳐도 지도의 핀은 그대로예요.'
            : '정확한 위치를 공개하지 않는 장소예요. 주소는 아래의 ‘위치 공개’에서 고쳐요.'}
        </p>
        <div className="w">
          <span className="lab" id="place-state">
            지금 상태
          </span>
          <div className="chips" role="group" aria-labelledby="place-state">
            {(Object.keys(STATES) as AdminPlace['state'][]).map((s) => (
              <button key={s} type="button" className="chip" aria-pressed={state === s} onClick={() => setState(s)}>
                {STATES[s]}
              </button>
            ))}
          </div>
          <p className="cap" style={{ marginTop: '8px' }}>
            마지막 확인일: {place.lastCheckedOn ?? '없음'}. 리뷰의 방문 날짜로만 바뀌어요.
          </p>
        </div>
        <div className="w">
          <span className="lab" id="place-check">
            확인 아이콘
          </span>
          <div className="chips" role="group" aria-labelledby="place-check" aria-describedby="place-check-help">
            {(Object.keys(CHECKS) as Check[]).map((c) => (
              <button
                key={c}
                type="button"
                className="chip"
                aria-pressed={check === c}
                disabled={c !== place.check && c === (place.hasOfficial ? 'UNOFFICIAL' : 'OFFICIAL')}
                onClick={() => setCheck(c)}
              >
                {CHECKS[c].name}
              </button>
            ))}
          </div>
          <p className="cap" id="place-check-help" style={{ marginTop: '8px' }}>
            {place.hasOfficial
              ? '공식 자료가 있는 곳이라 비공식은 붙일 수 없어요.'
              : '공식 자료가 없는 곳이에요. 언론 기사 1건이나 서로 다른 블로그 2건을 직접 확인했을 때만 비공식을 붙여요.'}
          </p>
        </div>
      </div>
      {message && (
        <p role={message.error ? 'alert' : 'status'} className={message.error ? 'bad' : 'sub'} style={{ marginTop: '14px' }}>
          {message.text}
        </p>
      )}
      <div className="ada">
        <button className="btn pri" type="submit" disabled={saving || Object.keys(changes).length === 0}>
          저장
        </button>
      </div>
    </form>
  );
}
