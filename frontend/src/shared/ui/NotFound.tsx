import { ButtonLink } from './Button';
import styles from './NotFound.module.css';

// 없거나 볼 수 없는 화면. 숨긴 것인지 권한이 없는 것인지 알리지 않는다
export function NotFound() {
  return (
    <section className={styles.page}>
      <title>찾는 화면이 없어요 | Re:There</title>
      <meta name="robots" content="noindex" />
      <h1>찾는 화면이 없어요</h1>
      <p>주소가 바뀌었거나 지워진 화면이에요.</p>
      <div className={styles.go}>
        <ButtonLink to="/" look="ink">
          첫 화면으로
        </ButtonLink>
        <ButtonLink to="/map">지도에서 찾기</ButtonLink>
      </div>
    </section>
  );
}
