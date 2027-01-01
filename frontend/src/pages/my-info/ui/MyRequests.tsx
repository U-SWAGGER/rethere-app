import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { progress, STEPS } from '@/entities/place-request';
import { api } from '@/shared/api';
import type { MyRequest } from '@/shared/api';
import { monthDay } from '@/shared/lib';
import { ButtonLink } from '@/shared/ui';
import styles from './MyInfo.module.css';

// 찾아 달라고 한 장소. 보낸 요청이 없으면 칸을 숨긴다. 중간발표까지 요청 단추를 숨기는 것과 맞춘다
export default function MyRequests() {
  const [list, setList] = useState<MyRequest[]>([]);

  // 못 읽어도 내 정보는 쓸 수 있다
  useEffect(() => {
    api<MyRequest[]>('/api/me/requests').then(setList, () => {});
  }, []);

  if (!list.length) return null;
  return (
    <section>
      <div className={styles.head}>
        <h2>찾아 달라고 한 장소</h2>
        <ButtonLink to="/request">새로 요청하기</ButtonLink>
      </div>
      <ul>
        {list.map((r) => {
          const { step, closed } = progress(r);
          return (
            <li key={r.id} className={styles.request}>
              <div className={styles.text}>
                <strong>{r.workTitle}</strong>
                <small>
                  {r.episode && `${r.episode} · `}
                  {r.scene}
                </small>
              </div>
              <div className={styles.progress}>
                {closed ? (
                  <small>{closed}</small>
                ) : (
                  <ol>
                    {STEPS.map((text, i) => (
                      <li key={text} aria-current={i === step ? 'step' : undefined}>
                        {text}
                      </li>
                    ))}
                  </ol>
                )}
                {r.placeId ? (
                  <Link to={`/places/${r.placeId}`} aria-label={`${r.workTitle} 장소 보기`}>
                    장소 보기
                  </Link>
                ) : (
                  <small>{monthDay(new Date(r.requestedAt).toLocaleDateString('sv-SE'))} 요청</small>
                )}
              </div>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
