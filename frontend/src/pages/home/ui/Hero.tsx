import type { ReactNode } from 'react';
import { useNavigate } from 'react-router';
import { SearchBox, TRY_WORDS } from '@/features/search';
import type { HomeData } from '../model/useHomeData';
import styles from './Hero.module.css';
import PlaceFrame from './PlaceFrame';

type Props = { kick: string; title: ReactNode; lead: ReactNode; placeholder: string; tryLabel?: string; data?: HomeData };

// 첫 자리. 왼쪽은 글과 찾기 칸, 오른쪽은 고정한 첫 장소다. 장소를 받지 못하면 왼쪽만 남는다
export default function Hero({ kick, title, lead, placeholder, tryLabel, data }: Props) {
  const navigate = useNavigate();
  const find = (q: string) => navigate(`/search?q=${encodeURIComponent(q)}`);
  const main = data?.places[0];

  return (
    <section className={styles.hero} data-solo={data && !main}>
      <div className={styles.copy}>
        <p className={styles.kick}>{kick}</p>
        <h1>{title}</h1>
        <p className={styles.lead}>{lead}</p>
        <div className={styles.find}>
          <SearchBox label="작품이나 장소 이름으로 찾기" placeholder={placeholder} value="" onSubmit={find} />
        </div>
        <div className={styles.words}>
          {tryLabel && <span>{tryLabel}</span>}
          {TRY_WORDS.map((word) => (
            <button key={word} type="button" onClick={() => find(word)}>
              {word}
            </button>
          ))}
        </div>
      </div>
      {/* 받는 동안 자리를 비워 둔다. 글이 밀리지 않는다 */}
      {!data && <div className={styles.wait} />}
      {main && data.lead && <PlaceFrame place={main} work={data.lead} big />}
    </section>
  );
}
