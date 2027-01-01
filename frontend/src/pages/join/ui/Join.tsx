import { useId } from 'react';
import type { FormEvent } from 'react';
import { PROVIDER } from '@/shared/api';
import { Button, Notice } from '@/shared/ui';
import { useJoin } from '../model/useJoin';
import Agreements from './Agreements';
import styles from './Join.module.css';

// 가입. 처음 로그인한 사람만 본다
export function Join() {
  const join = useJoin();
  const { me, failed, naming, name, error, saving } = join;
  const id = useId();

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (naming) join.save();
    else join.next();
  };

  return (
    <div className={styles.page}>
      <title>가입 | Re:There</title>
      <meta name="robots" content="noindex" />
      {!me && failed && (
        <Notice alert title="불러오지 못했어요" action={<Button onClick={join.retry}>다시 불러오기</Button>}>
          잠시 뒤에 다시 시도해 주세요.
        </Notice>
      )}
      {me && (
        <form onSubmit={submit} noValidate>
          {!naming ? (
            <>
              <h1>
                환영해요!
                <br />
                약관에 동의해 주세요
              </h1>
              <p className={styles.lead}>
                {me.providers[0] && `${PROVIDER[me.providers[0]]} 계정으로 로그인했어요. `}
                가입하려면 필수 항목에 동의해 주세요.
              </p>
              <Agreements
                agreed={join.agreed}
                all={join.all}
                ready={join.ready}
                onToggle={join.toggle}
                onToggleAll={join.toggleAll}
              />
            </>
          ) : (
            <>
              <h1>
                반가워요,
                <br />
                어떻게 부를까요?
              </h1>
              <p className={styles.lead}>이름은 리뷰와 공유한 여행에 보여요.</p>
              <div className={styles.name}>
                <label htmlFor={id}>이름</label>
                <small>{name.length} / 12</small>
                <input
                  id={id}
                  maxLength={12}
                  autoComplete="nickname"
                  autoFocus
                  aria-invalid={!!error && !name.trim()}
                  value={name}
                  onChange={(e) => join.type(e.target.value)}
                  placeholder="예: 유수"
                />
              </div>
              {error && (
                <p role="alert" className={styles.error}>
                  {error}
                </p>
              )}
              <Button look="ink" type="submit" disabled={saving}>
                시작하기
              </Button>
              <Button disabled={saving} onClick={join.back}>
                이전
              </Button>
            </>
          )}
        </form>
      )}
    </div>
  );
}
