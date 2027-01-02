import type { FormEvent } from 'react';
import { useMember } from '@/entities/user';
import { Button, Icon, Notice } from '@/shared/ui';
import { useFriends } from '../model/useFriends';
import styles from './Friends.module.css';

const GROUPS = [
  { state: 'RECEIVED', title: '받은 요청', note: '친구가 되고 싶어 해요', remove: '거절' },
  { state: 'SENT', title: '보낸 요청', note: '수락을 기다리고 있어요', remove: '취소' },
  { state: 'FRIEND', title: '내 친구', note: '', remove: '끊기' },
] as const;

// 친구: 받은 요청, 보낸 요청, 친구 목록, 코드로 요청
export function Friends() {
  const me = useMember();
  const f = useFriends(me?.id);
  if (!me) return null;
  const { data, busy, message } = f;

  const submit = (e: FormEvent) => {
    e.preventDefault();
    void f.add();
  };

  return (
    <div className={styles.page}>
      <title>친구 | Re:There</title>
      <meta name="robots" content="noindex" />
      <h1>친구</h1>
      {message && (
        <p role={message.error ? 'alert' : 'status'} className={message.error ? styles.error : styles.done}>
          {message.text}
        </p>
      )}
      {!data &&
        (f.failed ? (
          <Notice alert title="친구를 불러오지 못했어요" action={<Button onClick={f.retry}>다시 불러오기</Button>}>
            잠시 뒤에 다시 시도해 주세요.
          </Notice>
        ) : (
          <p role="status" className={styles.wait}>
            불러오고 있어요.
          </p>
        ))}
      {data && (
        <div className={styles.columns}>
          <div>
            {GROUPS.map((g) => {
              const list = data.list.filter((one) => one.state === g.state);
              return (
                list.length > 0 && (
                  <section key={g.state}>
                    <h2>
                      {g.title} {list.length}
                    </h2>
                    <ul>
                      {list.map((one) => (
                        <li key={one.id}>
                          <span className={styles.face} aria-hidden="true">
                            {[...one.nickname][0]}
                          </span>
                          <span className={styles.name}>
                            <strong>{one.nickname}</strong>
                            {g.note && <small>{g.note}</small>}
                          </span>
                          {one.state === 'RECEIVED' && (
                            <Button look="ink" disabled={busy} aria-label={`${one.nickname} 님 요청 수락`} onClick={() => f.accept(one)}>
                              수락
                            </Button>
                          )}
                          <button
                            type="button"
                            className={styles.text}
                            disabled={busy}
                            aria-label={`${one.nickname} 님 ${g.remove}`}
                            onClick={() => f.remove(one)}
                          >
                            {g.remove}
                          </button>
                        </li>
                      ))}
                    </ul>
                  </section>
                )
              );
            })}
            {!data.list.length && <Notice title="아직 친구가 없어요">친구 코드로 요청해 보세요.</Notice>}
          </div>
          <section className={styles.add}>
            <h2>친구 추가</h2>
            <form onSubmit={submit} noValidate>
              <input
                aria-label="친구 코드"
                autoComplete="off"
                value={f.code}
                onChange={(e) => f.type(e.target.value)}
                placeholder="친구 코드 여덟 자리"
              />
              <Button look="ink" type="submit" disabled={busy}>
                요청
              </Button>
            </form>
            <h3>내 친구 코드</h3>
            <p>친구에게 알려 주면 나를 찾을 수 있어요.</p>
            <div className={styles.code}>
              <strong>{data.code}</strong>
              <button type="button" className={styles.text} aria-label="내 친구 코드 복사" onClick={f.copy}>
                <Icon name="copy" size={18} />
                복사
              </button>
            </div>
          </section>
        </div>
      )}
    </div>
  );
}
