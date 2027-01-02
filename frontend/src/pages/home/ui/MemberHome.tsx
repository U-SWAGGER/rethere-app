import HomeBody from './HomeBody';

// 가입한 사람의 첫 화면. 작품을 더 많이 보여준다
export default function MemberHome() {
  return <HomeBody works={8} title="다시 그곳에" lead="다시 보고 싶은 드라마와 영화, 그 장소는 지금 어떤 모습일까요?" />;
}
