import { useCallback, useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Memo } from '@/shared/api';
import { Button, Icon } from '@/shared/ui';
import parts from './Parts.module.css';
import styles from './TripMemos.module.css';

const MAX = 60;

// 함께 쓰는 메모. 일행이면 누가 적었든 체크하고 고치고 지운다.
export default function TripMemos({ tripId, onChange }: { tripId: number; onChange: () => void }) {
  const { openLogin } = useAuth();
  const [memos, setMemos] = useState<Memo[]>();
  const [text, setText] = useState('');
  const [editing, setEditing] = useState<{ id: number; text: string }>();
  const [error, setError] = useState('');
  // 저장하고 있는 메모. 같은 메모만 두 번 보내지 않고, 다른 메모는 이어서 누를 수 있다
  const saving = useRef(new Set<number | 'new'>());
  const title = useRef<HTMLHeadingElement>(null);
  const edited = useRef<number>(undefined);
  const url = `/api/trips/${tripId}/memos`;

  const load = useCallback(() => api<Memo[]>(url).then(setMemos), [url]);

  useEffect(() => {
    load().catch(() => setError('메모를 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'));
  }, [load]);

  // 고치는 칸이 닫히면 키보드의 위치를 연필 단추로 돌려놓는다
  useEffect(() => {
    if (editing || edited.current === undefined) return;
    document.getElementById(`memo-edit-${edited.current}`)?.focus();
    edited.current = undefined;
  }, [editing]);

  const save = async (key: number | 'new', request: () => Promise<void>) => {
    if (saving.current.has(key)) return;
    saving.current.add(key);
    setError('');
    try {
      await request();
      onChange();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setError(`쓸 수 없는 글이에요. 한 줄에 ${MAX}자까지 적어 주세요.`);
      else if (status === 404)
        // 다른 일행이 먼저 지웠거나, 내가 더는 일행이 아니다
        await load().then(
          () => setError('그사이 지워진 메모예요. 목록을 새로 불러왔어요.'),
          () => {
            setMemos(undefined);
            setError('이 여행의 메모를 볼 수 없어요.');
          },
        );
      else setError('저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    } finally {
      saving.current.delete(key);
    }
  };

  const change = async (id: number, body: { content?: string; checked?: boolean }) => {
    const saved = await api<Memo>(`${url}/${id}`, 'PATCH', body);
    setMemos((list) => list?.map((m) => (m.id === id ? saved : m)));
  };

  const add = (e: FormEvent) => {
    e.preventDefault();
    if (!text.trim()) return;
    void save('new', async () => {
      const saved = await api<Memo>(url, 'POST', { content: text });
      setMemos((list) => [...(list ?? []), saved]);
      setText('');
    });
  };

  const close = () => {
    edited.current = editing?.id;
    setEditing(undefined);
  };

  const edit = (e: FormEvent, memo: Memo) => {
    e.preventDefault();
    const content = editing!.text.trim();
    if (!content) return;
    if (content === memo.content) return close();
    void save(memo.id, async () => {
      await change(memo.id, { content });
      close();
    });
  };

  const remove = (id: number) =>
    save(id, async () => {
      await api(`${url}/${id}`, 'DELETE');
      setMemos((list) => list?.filter((m) => m.id !== id));
      title.current?.focus();
    });

  return (
    <section className={parts.panel} aria-labelledby="memo-title">
      <h2 id="memo-title" ref={title} tabIndex={-1}>
        함께 쓰는 메모
      </h2>
      {error && (
        <p role="alert" className={parts.error}>
          {error}
        </p>
      )}
      {memos && (
        <>
          {!memos.length && <p className={parts.sub}>아직 적은 메모가 없어요.</p>}
          {memos.length > 0 && (
            <ul className={parts.rows}>
              {memos.map((m) => (
                <li key={m.id}>
                  {editing?.id === m.id ? (
                    <form className={styles.edit} onSubmit={(e) => edit(e, m)}>
                      <input
                        className={parts.input}
                        aria-label="메모 수정"
                        maxLength={MAX}
                        autoComplete="off"
                        autoFocus
                        value={editing.text}
                        onChange={(e) => setEditing({ id: m.id, text: e.target.value })}
                        onKeyDown={(e) => e.key === 'Escape' && close()}
                      />
                      <Button type="submit">저장</Button>
                      <button type="button" className={parts.text} onClick={close}>
                        취소
                      </button>
                    </form>
                  ) : (
                    <>
                      <button
                        type="button"
                        className={styles.check}
                        role="checkbox"
                        aria-checked={m.checked}
                        onClick={() => save(m.id, () => change(m.id, { checked: !m.checked }))}
                      >
                        <i>{m.checked && <Icon name="check" size={16} stroke={2.4} />}</i>
                        <span>
                          <span>{m.content}</span>
                          {/* 서버가 탈퇴한 사람의 이름 대신 주는 글이다 */}
                          <small>{m.authorName === '탈퇴한 일행' ? '탈퇴한 일행이 적음' : `${m.authorName} 님이 적음`}</small>
                        </span>
                      </button>
                      <button
                        type="button"
                        id={`memo-edit-${m.id}`}
                        className={parts.icon}
                        aria-label={`${m.content} 수정`}
                        onClick={() => setEditing({ id: m.id, text: m.content })}
                      >
                        <Icon name="pencil" size={18} />
                      </button>
                      <button type="button" className={parts.icon} aria-label={`${m.content} 지우기`} onClick={() => remove(m.id)}>
                        <Icon name="x" size={19} />
                      </button>
                    </>
                  )}
                </li>
              ))}
            </ul>
          )}
          <form className={`${parts.inline} ${styles.add}`} onSubmit={add}>
            <input
              className={parts.input}
              aria-label="새 메모"
              maxLength={MAX}
              autoComplete="off"
              value={text}
              onChange={(e) => setText(e.target.value)}
              placeholder="예: 우산 챙기기"
            />
            <Button type="submit">더하기</Button>
          </form>
          <p className={parts.hint}>일행 모두가 보고 수정할 수 있어요.</p>
        </>
      )}
    </section>
  );
}
