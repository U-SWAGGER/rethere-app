import { useId } from 'react';
import type { FormEvent, ReactNode } from 'react';
import { Button, ButtonLink } from '@/shared/ui';
import { useRequest } from '../model/useRequest';
import styles from './Request.module.css';

const STEPS = [
  ['요청을 모아요', '같은 장면을 찾는 요청은 하나로 합쳐요.'],
  ['후보를 찾아요', '기사와 공공자료에서 장소를 찾아요.'],
  ['사람이 확인해요', '근거가 있는지 운영자가 살펴봐요.'],
  ['지도에 올려요', '등록되면 요청한 분께 알려 드려요.'],
];

// 촬영지 찾기 요청. 중간발표까지는 이 화면으로 오는 단추를 숨긴다 [결정, 2026-12-28]
export function Request() {
  const r = useRequest();
  const { form, same } = r;

  const submit = (e: FormEvent) => {
    e.preventDefault();
    void r.send();
  };

  if (r.sent)
    return (
      <div className={styles.page}>
        <title>촬영지 찾기 요청 | Re:There</title>
        <h1>요청을 받았어요</h1>
        <p role="status" className={styles.sent}>
          ‘{r.sent}’의 장소를 찾으면 알려 드릴게요. 진행 상태는 내 정보에서 볼 수 있어요.
        </p>
        <div className={styles.actions}>
          <ButtonLink look="ink" to="/works">
            작품 둘러보기
          </ButtonLink>
          <Button onClick={r.again}>하나 더 요청하기</Button>
        </div>
      </div>
    );

  return (
    <div className={styles.page}>
      <title>촬영지 찾기 요청 | Re:There</title>
      <h1>어떤 장면의 장소를 찾아 드릴까요?</h1>
      <p className={styles.lead}>2023년 이후 작품도 요청하면 찾아서 등록해요.</p>
      <div className={styles.columns}>
        <form onSubmit={submit} noValidate>
          <Field label="작품 이름">
            {(id) => (
              <input
                id={id}
                maxLength={100}
                value={form.workTitle}
                onChange={(e) => r.type('workTitle', e.target.value)}
                placeholder="예: 폭싹 속았수다"
              />
            )}
          </Field>
          {same.length > 0 && (
            <section className={styles.same}>
              <h2>이미 찾고 있는 장면이에요</h2>
              <ul>
                {same.map((o) => (
                  <li key={o.id}>
                    <span>
                      {o.scene}
                      <small>{[o.workTitle, o.episode, `${o.waiting}명이 기다려요`].filter(Boolean).join(' · ')}</small>
                    </span>
                    <Button
                      disabled={o.mine || r.sending}
                      aria-label={`${o.scene}, ${o.mine ? '기다리는 중' : '저도 기다려요'}`}
                      onClick={() => r.wait(o)}
                    >
                      {o.mine ? '기다리는 중' : '저도 기다려요'}
                    </Button>
                  </li>
                ))}
              </ul>
            </section>
          )}
          <Field label="회차" note="몰라도 돼요">
            {(id) => (
              <input
                id={id}
                maxLength={20}
                value={form.episode}
                onChange={(e) => r.type('episode', e.target.value)}
                placeholder="예: 3화"
              />
            )}
          </Field>
          <Field label="기억나는 장면" note={`${form.scene.length} / 100`}>
            {(id) => (
              <textarea
                id={id}
                maxLength={100}
                value={form.scene}
                onChange={(e) => r.type('scene', e.target.value)}
                placeholder="예: 유채꽃밭 옆 돌담길을 나란히 걷던 장면"
              />
            )}
          </Field>
          <Field label="참고 링크" note="없어도 돼요">
            {(id) => (
              <input
                id={id}
                type="url"
                maxLength={500}
                value={form.link}
                onChange={(e) => r.type('link', e.target.value)}
                placeholder="https://"
              />
            )}
          </Field>
          {r.error && (
            <p role="alert" className={styles.error}>
              {r.error}
            </p>
          )}
          <Button look="ink" type="submit" disabled={r.sending}>
            요청 보내기
          </Button>
          <p className={styles.note}>
            작품 장면을 캡처한 사진은 받지 않아요. 누군가 살고 있는 집을 묻는 요청은 등록하지 않아요. 적은 장면은 운영자가
            확인한 뒤 다른 회원에게도 보여요.
          </p>
        </form>
        <aside className={styles.steps}>
          <h2>이렇게 찾아요</h2>
          <ol>
            {STEPS.map(([title, text], i) => (
              <li key={title}>
                <span aria-hidden="true">{i + 1}</span>
                <p>
                  <strong>{title}</strong>
                  {text}
                </p>
              </li>
            ))}
          </ol>
        </aside>
      </div>
    </div>
  );
}

function Field({ label, note, children }: { label: string; note?: string; children: (id: string) => ReactNode }) {
  const id = useId();
  return (
    <div className={styles.field}>
      <label htmlFor={id}>
        {label} {note && <small>{note}</small>}
      </label>
      {children(id)}
    </div>
  );
}
