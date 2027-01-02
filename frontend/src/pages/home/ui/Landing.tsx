import { ButtonLink, Icon } from '@/shared/ui';
import { useHomeData } from '../model/useHomeData';
import Hero from './Hero';
import styles from './Home.module.css';
import { PlaceCards, WorkCards } from './Picks';
import PlaceIndex from './PlaceIndex';
import Section from './Section';

// 로그인 전 첫 화면. 첫 문구는 팀이 아직 정하지 않아 전의 것을 그대로 쓴다 [미정] (#264)
export default function Landing() {
  const data = useHomeData(4);
  const others = data?.places.slice(1) ?? [];

  return (
    <>
      <Hero
        kick="장면을 채집하는 여행"
        title={
          <>
            화면을 지나
            <br />그 장소까지.
          </>
        }
        lead={
          <>
            오래 기억하고 싶은 장면이 있나요?
            <br />
            화면 밖으로 나와, 지금의 그 자리를 찾아갑니다.
          </>
        }
        placeholder="작품이나 장소 이름을 입력해 보세요"
        tryLabel="이렇게 찾아보세요"
        data={data}
      />
      {data?.lead && others.length > 0 && (
        <Section title="장면이 남아 있는 오늘의 그 자리." to={`/works/${data.lead.id}`} more="모두 보기">
          <PlaceCards places={others} work={data.lead} />
        </Section>
      )}
      {data && data.works.length > 0 && (
        <Section
          title="한 장면이 여행의 시작이 되도록."
          lead="작품 속에 오래 머물렀던 순간을 골라보세요. 그 장면을 찍은 곳을 찾아드려요."
          to="/works"
          more="작품 모두 보기"
        >
          <WorkCards works={data.works} />
        </Section>
      )}
      {/* 위의 칸이 정해진 뒤에 그린다. 먼저 나오면 아래로 밀린다 */}
      {data ? <PlaceIndex /> : <div className={styles.wait} />}
      <section className={styles.end}>
        <div>
          <p>시간이 지나도 남아 있는 풍경을 발견해 보세요.</p>
          <ButtonLink to="/map">
            <Icon name="map" size={18} />
            지도에서 촬영지 찾기
          </ButtonLink>
        </div>
      </section>
    </>
  );
}
