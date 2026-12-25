import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { api, ApiError } from '../api';
import type { Friends as FriendsData } from '../api';
import { useAuth, useMember } from '../auth';

const CODE_LENGTH = 8;

const GROUPS = [
  { state: 'RECEIVED', title: '받은 요청', note: '친구가 되고 싶어 해요', remove: '거절' },
  { state: 'SENT', title: '보낸 요청', note: '수락을 기다리고 있어요', remove: '취소' },
  { state: 'FRIEND', title: '내 친구', note: '', remove: '끊기' },
] as const;

// 친구: 받은 요청, 보낸 요청, 친구 목록, 코드로 요청
export default function Friends() {
  const me = useMember();
  const { openLogin } = useAuth();
  const [data, setData] = useState<FriendsData>();
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();
  const memberId = me?.id;

  const load = useCallback(() => api<FriendsData>('/api/friends').then(setData), []);

  useEffect(() => {
    if (memberId === undefined) return;
    load().catch(() => setMessage({ text: '불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.', error: true }));
  }, [memberId, load]);

  if (!me) return null;

  // 끝나면 성공이든 실패든 목록을 다시 읽는다. 그사이 상대가 취소했거나 먼저 요청했을 수 있다
  const run = async (path: string, method: string, done: string, body?: unknown, errors: Record<number, string> = {}) => {
    setBusy(true);
    try {
      await api(path, method, body);
      setMessage({ text: done });
      return true;
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setMessage({ text: errors[status] ?? '하지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
      return false;
    } finally {
      await load().catch(() => {});
      setBusy(false);
    }
  };

  const add = async (e: FormEvent) => {
    e.preventDefault();
    if (code.length !== CODE_LENGTH) return setMessage({ text: '코드 여덟 자리를 모두 적어 주세요.', error: true });
    if (code === data?.code) return setMessage({ text: '내 코드예요. 친구의 코드를 적어 주세요.', error: true });
    const sent = await run('/api/friends', 'POST', '친구 요청을 보냈어요.', { code }, {
      404: '없는 코드예요. 다시 확인해 주세요.',
      409: '이미 친구이거나 요청이 있어요. 목록을 확인해 주세요.',
    });
    if (sent) setCode('');
  };

  const copy = () =>
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(data!.code))
      .then(
        () => setMessage({ text: '친구 코드를 복사했어요.' }),
        () => setMessage({ text: '복사하지 못했어요. 코드를 직접 적어 주세요.', error: true }),
      );

  const gone = { 404: '그사이 바뀌었어요. 목록을 다시 확인해 주세요.' };

  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>친구 | Re:There</title>
      <meta name="robots" content="noindex" />
      <h1 className="h1">친구</h1>
      {message && (
        <p role={message.error ? 'alert' : 'status'} className={message.error ? 'bad' : 'sub'} style={{ marginTop: '14px' }}>
          {message.text}
        </p>
      )}
      {data && (
        <div className="meg">
          <div>
            {GROUPS.map((g) => {
              const list = data.list.filter((f) => f.state === g.state);
              return (
                list.length > 0 && (
                  <section key={g.state} style={{ marginBottom: '32px' }}>
                    <h2 className="h2" style={{ fontSize: '23px' }}>
                      {g.title} {list.length}
                    </h2>
                    {list.map((f) => (
                      <div key={f.id} className="mer">
                        <span className="av" aria-hidden="true">
                          {[...f.nickname][0]}
                        </span>
                        <span style={{ flex: '1', minWidth: '0' }}>
                          <strong style={{ fontWeight: '600' }}>{f.nickname}</strong>
                          {g.note && (
                            <span className="cap" style={{ display: 'block' }}>
                              {g.note}
                            </span>
                          )}
                        </span>
                        {f.state === 'RECEIVED' && (
                          <button
                            type="button"
                            className="btn sec2"
                            style={{ minHeight: '44px', padding: '0 16px', fontSize: '15px' }}
                            disabled={busy}
                            aria-label={`${f.nickname} 님 요청 수락`}
                            onClick={() =>
                              run(`/api/friends/${f.id}/accept`, 'POST', `${f.nickname} 님과 친구가 됐어요.`, undefined, gone)
                            }
                          >
                            수락
                          </button>
                        )}
                        <button
                          type="button"
                          className="txt"
                          style={{ fontSize: '15px' }}
                          disabled={busy}
                          aria-label={`${f.nickname} 님 ${g.remove}`}
                          onClick={() =>
                            run(`/api/friends/${f.id}`, 'DELETE', `${f.nickname} 님을 목록에서 지웠어요.`, undefined, gone)
                          }
                        >
                          {g.remove}
                        </button>
                      </div>
                    ))}
                  </section>
                )
              );
            })}
            {!data.list.length && <p className="sub">아직 친구가 없어요. 친구 코드로 요청해 보세요.</p>}
          </div>
          <section>
            <h2 className="h2" style={{ fontSize: '23px' }}>
              친구 추가
            </h2>
            <div className="mer">
              <span style={{ flex: '1', minWidth: '0' }}>
                <strong style={{ display: 'block', fontWeight: '600' }}>내 친구 코드</strong>
                <span className="cap">친구에게 알려 주면 나를 찾을 수 있어요</span>
              </span>
              <strong style={{ fontWeight: '700', letterSpacing: '.06em' }}>{data.code}</strong>
              <button type="button" className="txt" style={{ fontSize: '15px' }} aria-label="내 친구 코드 복사" onClick={copy}>
                복사
              </button>
            </div>
            <form style={{ paddingTop: '8px', display: 'flex', gap: '8px' }} onSubmit={add} noValidate>
              <input
                className="fld"
                aria-label="친구 코드"
                autoComplete="off"
                value={code}
                onChange={(e) => {
                  // 붙여 넣은 글의 빈칸을 뺀 다음에 자른다
                  setCode(e.target.value.replace(/\s/g, '').toUpperCase().slice(0, CODE_LENGTH));
                  setMessage(undefined);
                }}
                placeholder="친구 코드 여덟 자리"
              />
              <button className="btn sec2" type="submit" disabled={busy}>
                요청
              </button>
            </form>
          </section>
        </div>
      )}
    </section>
  );
}
