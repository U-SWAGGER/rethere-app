import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';
import type { PlaceList, SavedPlace } from '../lists';
import Check from './Check';

type Props = {
  /** 있으면 이 장소를 넣을 목록을 고르고, 없으면 새 목록만 만든다 */
  place?: SavedPlace;
  /** 기본 목록을 뺀 목록 */
  lists: PlaceList[];
  reload: () => Promise<void>;
  onCreated: (id: number) => void;
  onClose: () => void;
};

// 목록에 넣고 빼는 창, 새 목록을 만드는 창
export default function ListDialog({ place, lists, reload, onCreated, onClose }: Props) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const [name, setName] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const title = place ? '목록에 넣기' : '새 목록';

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  const run = async (request: () => Promise<void>) => {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      await request();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        ref.current?.close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else if (status === 400) setError('쓸 수 없는 이름이에요. 다른 이름을 적어 주세요.');
      else if (status === 409) setError('같은 이름의 목록이 있어요.');
      else if (status === 404) setError('그사이 지운 목록이거나 볼 수 없는 장소예요.');
      else setError('바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    // 중간에 실패해도 이미 바뀐 것은 보여준다
    await reload().catch(() => {});
    setBusy(false);
  };

  const create = (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return setError('목록 이름을 적어 주세요.');
    void run(async () => {
      const { id } = await api<{ id: number }>('/api/lists', 'POST', { name });
      setName('');
      if (place) return api(`/api/lists/${id}/places/${place.placeId}`, 'PUT');
      onCreated(id);
      ref.current?.close();
    });
  };

  return (
    <dialog ref={ref} className="dlg" aria-label={title} onClose={onClose}>
      <div style={{ marginBottom: '14px', display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
        <div style={{ minWidth: '0' }}>
          <h2 className="h2" style={{ fontSize: '23px' }}>
            {title}
          </h2>
          {place && <p className="sub">{place.name}</p>}
        </div>
        <button
          type="button"
          className="ib"
          style={{ flex: 'none', margin: '-6px -8px 0 0' }}
          aria-label="닫기"
          onClick={() => ref.current?.close()}
        >
          <svg
            width="22"
            height="22"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
          >
            <path d="M6 6l12 12M18 6 6 18" />
          </svg>
        </button>
      </div>
      {place &&
        lists.map((l) => {
          const on = l.placeIds.includes(place.placeId);
          return (
            <button
              key={l.id}
              type="button"
              className="agr"
              style={{ width: '100%', borderTop: '1px solid var(--line)' }}
              role="checkbox"
              aria-checked={on}
              aria-disabled={busy}
              onClick={() => run(() => api(`/api/lists/${l.id}/places/${place.placeId}`, on ? 'DELETE' : 'PUT'))}
            >
              <Check on={on} />
              <span style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>{l.name}</span>
              <span className="cap">{l.placeIds.length}곳</span>
            </button>
          );
        })}
      <form style={{ marginTop: '14px', display: 'flex', gap: '8px' }} onSubmit={create} noValidate>
        <input
          className="fld"
          aria-label="새 목록 이름"
          maxLength={20}
          autoComplete="off"
          value={name}
          onChange={(e) => setName(e.target.value)}
          placeholder="예: 주말 강릉 갈 곳"
        />
        <button className="btn pri" type="submit" style={{ flex: 'none' }} aria-disabled={busy}>
          만들기
        </button>
      </form>
      {error && (
        <p role="alert" className="bad" style={{ marginTop: '12px' }}>
          {error}
        </p>
      )}
    </dialog>
  );
}
