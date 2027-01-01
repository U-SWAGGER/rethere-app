import { useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { PlaceList, SavedPlace } from '@/entities/list';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import { Button, Dialog, Icon } from '@/shared/ui';
import styles from './ListDialog.module.css';

type Props = {
  /** 있으면 이 장소를 넣을 목록을 고르고, 없으면 새 목록만 만든다 */
  place?: SavedPlace;
  /** 기본 목록을 뺀 목록 */
  lists: PlaceList[];
  reload: () => Promise<void>;
  onCreated: (id: number) => void;
  onClose: () => void;
};

const FAILED: Record<number, string> = {
  400: '쓸 수 없는 이름이에요. 다른 이름을 적어 주세요.',
  404: '그사이 지운 목록이거나 볼 수 없는 장소예요.',
  409: '같은 이름의 목록이 있어요.',
};

// 목록에 넣고 빼는 창, 새 목록을 만드는 창
export default function ListDialog({ place, lists, reload, onCreated, onClose }: Props) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const [name, setName] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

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
      } else setError(FAILED[status] ?? '바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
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

  // 보내는 동안 disabled로 막으면 키보드의 위치를 잃는다. aria-disabled로 알리고 run이 막는다
  return (
    <Dialog ref={ref} title={place ? '목록에 넣기' : '새 목록'} sub={place?.name ?? undefined} onClose={onClose}>
      {place &&
        lists.map((l) => {
          const on = l.placeIds.includes(place.placeId);
          return (
            <button
              key={l.id}
              type="button"
              className={styles.pick}
              role="checkbox"
              aria-checked={on}
              aria-disabled={busy}
              onClick={() => run(() => api(`/api/lists/${l.id}/places/${place.placeId}`, on ? 'DELETE' : 'PUT'))}
            >
              <i>{on && <Icon name="check" size={16} stroke={2.4} />}</i>
              <span>{l.name}</span>
              <small>{l.placeIds.length}곳</small>
            </button>
          );
        })}
      <form className={styles.form} onSubmit={create} noValidate>
        <input
          aria-label="새 목록 이름"
          maxLength={20}
          autoComplete="off"
          value={name}
          onChange={(e) => setName(e.target.value)}
          placeholder="예: 주말 강릉 갈 곳"
        />
        <Button look="ink" type="submit" aria-disabled={busy}>
          만들기
        </Button>
      </form>
      {error && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
    </Dialog>
  );
}
