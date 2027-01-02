import HomeBody from './HomeBody';

// 로그인 전 첫 화면. 첫 문구는 SNS, 발표와 같은 말을 쓴다. 줄이면 모든 곳이 확인된 것처럼 읽힌다 (docs/01, #264)
export default function Landing() {
  return <HomeBody works={4} title="추억 속 그 장면, 진짜 찍은 곳인지 확인하고 떠나요." />;
}
