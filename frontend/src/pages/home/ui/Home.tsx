import { useAuth } from '@/entities/user';
import { whichHome } from '../model/homePicks';
import styles from './Home.module.css';
import Landing from './Landing';
import MemberHome from './MemberHome';

// 첫 화면. 로그인 전에는 랜딩, 가입한 사람에게는 홈을 보여준다
export function Home() {
  const { me } = useAuth();
  const kind = whichHome(me);
  return (
    <div className={styles.page}>
      <title>Re:There 다시 그곳에</title>
      {kind === 'wait' && <div className={styles.wait} aria-busy="true" />}
      {kind === 'landing' && <Landing />}
      {kind === 'home' && <MemberHome />}
      {/* 촬영지 찾기 요청(#64) 단추는 중간발표에서 숨긴다 [결정, 2026-12-28]. 발표 뒤에 /request로 가는 단추를 붙인다 */}
    </div>
  );
}
