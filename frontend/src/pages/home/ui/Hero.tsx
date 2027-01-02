import { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { SearchBox } from '@/features/search';
import { ButtonLink, Icon } from '@/shared/ui';
import { Logo } from '@/widgets/layout';
import type { HomeData } from '../model/useHomeData';
import Film from './Film';
import styles from './Hero.module.css';
import Postmark from './Postmark';

type Props = { title: string; lead?: string; data?: HomeData };

// 첫 자리. 왼쪽은 글, 오른쪽은 필름이고 그 아래에 찾기 칸과 인기 작품이 있다
export default function Hero({ title, lead, data }: Props) {
  const navigate = useNavigate();
  const [scene, setScene] = useState(0);
  const find = (q: string) => navigate(`/search?q=${encodeURIComponent(q)}`);
  const works = data?.works.slice(0, 5) ?? [];

  return (
    <section className={styles.hero}>
      <Film works={data?.works} no={scene} onScene={setScene} />
      <Postmark id="hero-mark" className={styles.mark} />
      <div className={styles.copy}>
        <p className={styles.kick}>TRAVEL • FILM • MEMORY</p>
        <div className={styles.logo}>
          <Logo />
        </div>
        <h1>{title}</h1>
        {lead && <p className={styles.lead}>{lead}</p>}
        <ButtonLink look="ink" to="/works" className={styles.start}>
          지금 시작하기
          <Icon name="arrow-right" size={20} />
        </ButtonLink>
      </div>
      <div className={styles.search}>
        <div className={styles.find}>
          <SearchBox label="작품이나 장소 이름으로 찾기" placeholder="작품, 장소, 지역을 찾아보세요" value="" onSubmit={find} />
        </div>
        {works.length > 0 && (
          <div className={styles.popular}>
            <strong id="popular">인기 작품 바로가기</strong>
            <nav aria-labelledby="popular">
              {/* 필름의 가운데에 있는 작품을 채워 보여준다 */}
              {works.map((w, i) => (
                <Link key={w.id} to={`/works/${w.id}`} data-on={i === scene}>
                  {w.title}
                </Link>
              ))}
            </nav>
            <Link to="/works" className={styles.all}>
              전체 보기
              <Icon name="arrow-right" size={18} stroke={1.6} />
            </Link>
          </div>
        )}
      </div>
    </section>
  );
}
