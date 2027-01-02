import { useEffect, useState } from 'react';
import { api } from '@/shared/api';
import type { TripChange } from '@/shared/api';
import { ago } from '@/shared/lib';
import { tripChangeText } from '../model/tripChange';
import parts from './Parts.module.css';

const FIRST = 5;

// 누가 어디에서 무엇을 했는지. 바뀐 내용은 서버도 모른다. changed가 바뀌면 새로 불러온다.
export default function TripChanges({ tripId, changed }: { tripId: number; changed: number }) {
  const [changes, setChanges] = useState<TripChange[]>();
  const [failed, setFailed] = useState(false);
  const [all, setAll] = useState(false);

  useEffect(() => {
    // 먼저 부른 답이 늦게 와서 새 목록을 덮지 않게 한다
    let open = true;
    api<TripChange[]>(`/api/trips/${tripId}/changes`).then(
      (list) => {
        if (!open) return;
        setChanges(list);
        setFailed(false);
      },
      () => open && setFailed(true),
    );
    return () => {
      open = false;
    };
  }, [tripId, changed]);

  return (
    <section className={parts.panel} aria-labelledby="change-title">
      <h2 id="change-title">변경 로그</h2>
      {failed && (
        <p role="alert" className={parts.error}>
          변경 로그를 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.
        </p>
      )}
      {changes?.length === 0 && <p className={parts.sub}>아직 바뀐 것이 없어요.</p>}
      {changes && changes.length > 0 && (
        <ul className={parts.rows}>
          {(all ? changes : changes.slice(0, FIRST)).map((c) => (
            <li key={c.id}>
              <span className={parts.grow}>{tripChangeText(c)}</span>
              <span className={parts.hint}>{ago(c.at)}</span>
            </li>
          ))}
        </ul>
      )}
      {!all && changes && changes.length > FIRST && (
        <button type="button" className={parts.text} onClick={() => setAll(true)}>
          더 보기
        </button>
      )}
    </section>
  );
}
