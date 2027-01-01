import { CheckMark } from '@/entities/place';
import { Prose, ProsePage } from '@/shared/ui';
import styles from './Rule.module.css';

// 확인 기준. 팀이 정한 것만 적는다 (docs/01 7장, docs/02 "확인 아이콘", docs/11)
export function Rule() {
  return (
    <ProsePage title="확인 기준">
      <Prose>
        <p>촬영지와 지금 모습을 이렇게 확인해요</p>

        <section>
          <h2>확인 표시</h2>
          <p>이곳에서 촬영했다는 것을 무엇으로 확인했는지 알려드려요. 작품마다가 아니라 장소마다 하나씩 붙어요.</p>
          <ul className={styles.checks}>
            <li>
              <CheckMark check="OFFICIAL" />
              <span>
                <strong>공식</strong> 지자체나 제작사의 발표 같은 공식 자료가 하나 이상 있어요.
              </span>
            </li>
            <li>
              <CheckMark check="UNOFFICIAL" />
              <span>
                <strong>비공식 (관리자 인증)</strong> 공식 자료는 없지만, 언론 기사 하나나 서로 다른 블로그 두 개를 관리자가 확인했어요.
              </span>
            </li>
            <li>
              <CheckMark check="UNVERIFIED" />
              <span>
                <strong>미분류</strong> 아직 확인하지 못했어요.
              </span>
            </li>
          </ul>
          <p>같은 보도자료를 옮긴 기사는 여러 개여도 하나로 세요. 정확한 위치를 공개하지 않는 곳에는 표시를 붙이지 않아요.</p>
        </section>

        <section>
          <h2>마지막 확인일</h2>
          <p>다녀온 사람이 리뷰에 적은 방문 날짜예요. 리뷰를 쓴 날이 아니에요.</p>
          <p>아직 다녀온 기록이 없으면 날짜를 적지 않아요.</p>
        </section>

        <section>
          <h2>방문 상태</h2>
          <p>“방문 가능”은 그곳에 갈 수 있다는 뜻이에요. 지금 영업 중이라는 뜻은 아니에요.</p>
          <p>갈 수 있는지 아직 모르는 곳은 “확인 중”으로 보여드려요. 리뷰는 참고로만 보고, 방문 상태를 바꾸지 않아요.</p>
          <p>없어진 촬영지도 지우지 않고, 없어졌다고 알려 드려요.</p>
        </section>

        <section>
          <h2>출처</h2>
          <p>근거가 된 자료는 유형과 날짜, 링크로만 보여드려요. 내용은 원문에서 볼 수 있어요.</p>
          <p>
            영진해변의 핀 위치는{' '}
            <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">
              © OpenStreetMap contributors
            </a>
            의 자료이고,{' '}
            <a href="https://opendatacommons.org/licenses/odbl/1-0/" target="_blank" rel="noopener noreferrer">
              ODbL
            </a>{' '}
            조건으로 써요.
          </p>
        </section>
      </Prose>
    </ProsePage>
  );
}
