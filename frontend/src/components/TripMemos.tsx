import { useCallback, useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { api, ApiError } from '../api';
import type { Memo } from '../api';
import { useAuth } from '../auth';

const MAX = 60;
const ICON = {
  viewBox: '0 0 24 24',
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: '1.8',
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
  'aria-hidden': true,
} as const;

// 함께 쓰는 메모. 일행이면 누가 적었든 체크하고 고치고 지운다. 여행이 바뀌면 글이 섞이지 않게 key에 여행 번호를 준다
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
    <section className="tpb" aria-labelledby="memo-title">
      <h2 className="h2" id="memo-title" ref={title} tabIndex={-1}>
        함께 쓰는 메모
      </h2>
      {error && (
        <p role="alert" className="bad" style={{ marginTop: '10px' }}>
          {error}
        </p>
      )}
      {memos && (
        <>
          {!memos.length && (
            <p className="sub" style={{ marginTop: '10px' }}>
              아직 적은 메모가 없어요.
            </p>
          )}
          {memos.length > 0 && (
            <ul className="xl">
              {memos.map((m) => (
                <li key={m.id} className="xr">
                  {editing?.id === m.id ? (
                    <form style={{ flex: '1', display: 'flex', alignItems: 'center', gap: '8px' }} onSubmit={(e) => edit(e, m)}>
                      <input
                        className="fld"
                        aria-label="메모 고치기"
                        maxLength={MAX}
                        autoComplete="off"
                        autoFocus
                        value={editing.text}
                        onChange={(e) => setEditing({ id: m.id, text: e.target.value })}
                        onKeyDown={(e) => e.key === 'Escape' && close()}
                      />
                      <button type="submit" className="btn sec2">
                        저장
                      </button>
                      <button type="button" className="txt" onClick={close}>
                        취소
                      </button>
                    </form>
                  ) : (
                    <>
                      <button
                        type="button"
                        className="agr"
                        role="checkbox"
                        aria-checked={m.checked}
                        onClick={() => save(m.id, () => change(m.id, { checked: !m.checked }))}
                      >
                        <span className="ck" data-on={m.checked} style={{ flex: 'none' }}>
                          <svg width="16" height="16" {...ICON}>
                            <path d="M6 12.500l4 4 8-9" />
                          </svg>
                        </span>
                        <span>
                          <span style={m.checked ? { textDecoration: 'line-through', color: 'var(--muted)' } : undefined}>
                            {m.content}
                          </span>
                          <span className="cap" style={{ display: 'block' }}>
                            {/* 서버가 탈퇴한 사람의 이름 대신 주는 글이다 */}
                            {m.authorName === '탈퇴한 일행' ? '탈퇴한 일행이 적음' : `${m.authorName} 님이 적음`}
                          </span>
                        </span>
                      </button>
                      <button
                        type="button"
                        id={`memo-edit-${m.id}`}
                        className="ib"
                        aria-label={`${m.content} 고치기`}
                        onClick={() => setEditing({ id: m.id, text: m.content })}
                      >
                        <svg width="20" height="20" {...ICON}>
                          <path d="M4.500 19.500l1-4.500L16 4.500l3.500 3.500L9 18.500ZM13.500 7l3.500 3.500" />
                        </svg>
                      </button>
                      <button type="button" className="ib" aria-label={`${m.content} 지우기`} onClick={() => remove(m.id)}>
                        <svg width="20" height="20" {...ICON}>
                          <path d="M6 6l12 12M18 6 6 18" />
                        </svg>
                      </button>
                    </>
                  )}
                </li>
              ))}
            </ul>
          )}
          <form style={{ marginTop: '16px', display: 'flex', gap: '8px' }} onSubmit={add}>
            <input
              className="fld"
              aria-label="새 메모"
              maxLength={MAX}
              autoComplete="off"
              value={text}
              onChange={(e) => setText(e.target.value)}
              placeholder="예: 우산 챙기기"
            />
            <button type="submit" className="btn sec2">
              더하기
            </button>
          </form>
          <p className="cap" style={{ marginTop: '8px' }}>
            일행 모두가 보고 고칠 수 있어요.
          </p>
        </>
      )}
    </section>
  );
}
