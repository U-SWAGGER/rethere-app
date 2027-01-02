import { Link } from 'react-router';
import { useNarrow } from '@/shared/lib';
import { Icon } from '@/shared/ui';
import { useHomeData } from '../model/useHomeData';
import DayPick from './DayPick';
import Dusk from './Dusk';
import Hero from './Hero';
import styles from './HomeBody.module.css';
import Journal from './Journal';
import LastRecord from './LastRecord';
import { PlaceCards, WorkCards } from './Picks';
import PlaceIndex from './PlaceIndex';
import Postmark from './Postmark';
import Section from './Section';

/** 이 폭부터는 기록장 카드를 작품 아래로 내리고, 그림 지도 없이 기록 하나만 둔다. CSS의 폭과 같아야 한다 */
const NARROW = 700;

/** 가입한 사람의 작품 수. 인기 작품은 이 가운데 앞의 다섯이다 */
const MOST = 8;

type Props = { works: number; title: string; lead?: string };

// 로그인 전과 후의 홈이 함께 쓰는 배치
export default function HomeBody({ works, title, lead }: Props) {
  const data = useHomeData(MOST);
  const narrow = useNarrow(NARROW);

  return (
    <div className={styles.home}>
      <Hero title={title} lead={lead} data={data} />
      {!data && <div className={styles.wait} />}
      {data && (
        <>
          <div className={styles.picks}>
            {data.lead && data.places.length > 0 && (
              <div className={styles.film}>
                <Section title="추천 촬영지">
                  <PlaceCards places={data.places} work={data.lead} />
                </Section>
              </div>
            )}
            {!narrow && <Journal />}
            <Postmark id="journal-mark" className={styles.mark} />
          </div>
          {data.works.length > 0 && (
            <Section title="이 장면, 기억나세요?" to="/works" more={data.total && !narrow ? `작품 ${data.total}편 모두 보기` : '작품 모두 보기'}>
              <WorkCards works={data.works.slice(0, works)} />
            </Section>
          )}
          <DayPick places={data.places} />
          {narrow && <Journal />}
          {narrow ? <LastRecord places={data.places} /> : <PlaceIndex places={data.places} />}
          <section className={styles.leave}>
            <p lang="en">EVERY PLACE HOLDS A SCENE.</p>
            <Link to="/map">
              지금, 떠나볼까요?
              <Icon name="arrow-right" size={19} />
            </Link>
          </section>
          <div className={styles.end}>
            <Dusk />
            <div>
              <button type="button" aria-label="맨 위로" onClick={() => scrollTo({ top: 0, behavior: 'smooth' })}>
                <Icon name="arrow-up" size={20} stroke={1.5} />
              </button>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
