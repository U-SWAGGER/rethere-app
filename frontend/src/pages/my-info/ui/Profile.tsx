import { useId, useRef } from 'react';
import type { FormEvent } from 'react';
import { PROVIDER } from '@/shared/api';
import type { Me } from '@/shared/api';
import { Button } from '@/shared/ui';
import { useName } from '../model/useName';
import styles from './MyInfo.module.css';

// 이름과 로그인한 회사, 이름 고치기
export default function Profile({ me }: { me: Me }) {
  const { name, saving, message, start, type, cancel, save } = useName();
  const opener = useRef<HTMLButtonElement>(null);
  const id = useId();
  const editing = name !== undefined;

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (await save()) opener.current?.focus();
  };
  const close = () => {
    cancel();
    opener.current?.focus();
  };

  return (
    <div>
      <div className={styles.profile}>
        <span className={styles.face} aria-hidden="true">
          {[...(me.nickname ?? '')][0]}
        </span>
        <div>
          <h1>{me.nickname}</h1>
          <p>{me.providers.map((p) => PROVIDER[p]).join(', ')} 계정으로 로그인</p>
        </div>
        <Button ref={opener} aria-expanded={editing} onClick={editing ? close : start}>
          이름 고치기
        </Button>
      </div>
      {editing && (
        <form className={styles.form} onSubmit={submit} noValidate>
          <label htmlFor={id}>새 이름</label>
          <input
            id={id}
            maxLength={12}
            autoComplete="nickname"
            autoFocus
            placeholder="12자까지"
            value={name}
            onChange={(e) => type(e.target.value)}
          />
          <div>
            <Button look="ink" type="submit" disabled={saving}>
              저장
            </Button>
            <Button onClick={close}>취소</Button>
          </div>
        </form>
      )}
      {message && (
        <p role={message.error ? 'alert' : 'status'} className={message.error ? styles.error : styles.done}>
          {message.text}
        </p>
      )}
    </div>
  );
}
