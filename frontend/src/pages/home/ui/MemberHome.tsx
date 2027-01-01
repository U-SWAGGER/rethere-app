import { useHomeData } from '../model/useHomeData';
import Hero from './Hero';
import styles from './Home.module.css';
import { PlaceCards, WorkCards } from './Picks';
import Section from './Section';

// 가입한 사람의 첫 화면
export default function MemberHome() {
  const data = useHomeData(8);
  const others = data?.places.slice(1) ?? [];

  return (
    <>
      <Hero
        kick="SCENE → PLACE"
        title="다시 그곳에"
        lead={
          <>
            다시 보고 싶은 드라마와 영화,
            <br />그 장소는 지금 어떤 모습일까요?
          </>
        }
        placeholder="작품이나 장소 이름으로 찾기"
        data={data}
      />
      {!data && <div className={styles.wait} />}
      {data?.lead && others.length > 0 && (
        <Section title="지금, 그 자리" to={`/map?work=${data.lead.id}`} more="지도에서 더보기">
          <PlaceCards places={others} work={data.lead} />
        </Section>
      )}
      {data && data.works.length > 0 && (
        <Section title="다시 보고 싶은 작품" to="/works" more="더보기">
          <WorkCards works={data.works} />
        </Section>
      )}
    </>
  );
}
