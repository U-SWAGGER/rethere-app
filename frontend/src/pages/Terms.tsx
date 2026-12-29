import { Link } from 'react-router';
import Blank from '../components/Blank';

// 이용약관. 실제로 만든 기능만 적는다. 기능이 바뀌면 글도 고친다 (docs/17).
// 시행한 뒤에 글을 바꾸면 이 글을 지우지 말고 시행일과 함께 남긴다. 누가 어느 글에 동의했는지는 동의한 때로 안다 (V5)
export default function Terms() {
  return (
    <div className="wk wrap rule legal">
      <title>이용약관 | Re:There</title>
      <h1>이용약관</h1>
      <TermsText />
    </div>
  );
}

// 본문. 가입 화면의 창에서도 쓴다
export function TermsText() {
  return (
    <>
      <p className="pl-lead">
        시행일: <Blank>시행일</Blank>
      </p>

      <section className="pl-sec">
        <h2>제1조 서비스</h2>
        <p>
          Re:There(리데어)는 드라마와 영화의 촬영지를 찾고, 여행 일정을 짜고, 다녀온 곳의 리뷰를 남기는 서비스입니다.{' '}
          <Blank>운영하는 팀 이름</Blank>이 운영합니다.
        </p>
      </section>

      <section className="pl-sec">
        <h2>제2조 가입</h2>
        <ul>
          <li>
            <strong>만 14세 이상</strong>이면 카카오, 네이버, 구글 계정으로 가입할 수 있습니다.
          </li>
          <li>작품과 촬영지, 리뷰는 가입하지 않아도 볼 수 있습니다. 리뷰 쓰기, 일정, 저장은 가입해야 쓸 수 있습니다.</li>
        </ul>
      </section>

      <section className="pl-sec">
        <h2>제3조 공개되는 것</h2>
        <ul>
          <li>
            <strong>리뷰는 누구나 볼 수 있습니다.</strong> 이름, 장소, 방문한 날짜, 본 작품, 별점, 현장
            상태, 고른 문구, 글, 사진, 고쳤는지가 함께 보입니다.
          </li>
          <li>
            여행 기록은 링크가 있으면 로그인하지 않아도 볼 수 있습니다. 리뷰가 없어도 여행 제목이 보입니다. 여행에서
            나가면 3일 뒤에 닫힙니다.
          </li>
          <li>
            일정은 일행과, 보기 링크를 받은 사람만 볼 수 있습니다. 보기 링크에는 여행 제목과 날짜, 촬영지와 촬영지에 적은
            메모, 식사로 적은 이름이 보입니다. 숙소와 기타로 적은 것은 보이지 않습니다. 메모에 예약 번호나 주소는 적지
            마세요.
          </li>
          <li>
            <strong>보낸 보기 링크는 끌 수 없습니다.</strong> 여행을 지우면 열리지 않습니다.
          </li>
          <li>정산과 공유 메모는 일행만 볼 수 있습니다.</li>
          <li>
            촬영지 찾기 요청은 운영자가 확인하면 작품, 회차, 장면이 다른 회원에게 보입니다. 누가 보냈는지와 참고 링크는 보이지
            않습니다.
          </li>
        </ul>
      </section>

      <section className="pl-sec">
        <h2>제4조 하면 안 되는 것</h2>
        <ul>
          <li>가지 않은 곳의 리뷰를 쓰는 것</li>
          <li>드라마나 영화의 장면, 포스터처럼 다른 사람에게 권리가 있는 사진을 올리는 것</li>
          <li>다른 사람의 얼굴, 사는 집, 연락처를 허락 없이 올리는 것</li>
          <li>욕설, 광고, 거짓 정보를 올리는 것</li>
          <li>서비스를 방해하거나 다른 사람의 정보를 모으는 것</li>
        </ul>
        <p>
          <strong>이런 글과 사진은 알리지 않고 지울 수 있습니다.</strong> 여러 번 되풀이하면{' '}
          <strong>계정을 정지할 수 있습니다.</strong> 정지하면 풀 때까지 로그인할 수 없고, 정해진 기한은 없습니다.{' '}
          <Link to="/help">고객센터</Link>로 문의하면 운영자가 확인하고 풀지 정합니다.
        </p>
      </section>

      <section className="pl-sec">
        <h2>제5조 내가 올린 글과 사진</h2>
        <p>
          권리는 올린 사람에게 있습니다. 서비스는 글과 사진을 서비스 안에서 보여 주고, 크기를 바꾸고, 저장하는 데만
          씁니다.
        </p>
      </section>

      <section className="pl-sec">
        <h2>제6조 촬영지 정보</h2>
        <ul>
          <li>촬영지의 상태, 휴무일, 위치는 실제와 다를 수 있습니다. 가기 전에 직접 확인해 주세요.</li>
          <li>사는 집, 사유지, 출입을 막은 곳에는 들어가지 마세요.</li>
        </ul>
      </section>

      <section className="pl-sec">
        <h2>제7조 정산</h2>
        <p>
          정산은 계산을 돕는 기능입니다. <strong>서비스는 돈을 보내거나 맡지 않고, 계좌를 저장하지 않습니다.</strong> 보내기
          전에 금액을 확인해 주세요.
        </p>
      </section>

      <section className="pl-sec">
        <h2>제8조 탈퇴</h2>
        <p>
          <Link to="/me">내 정보</Link>에서 언제든 탈퇴할 수 있고, <strong>탈퇴하면 되돌릴 수 없습니다.</strong> 계정이 정지됐으면
          고객센터로 요청해 주세요. 지워지는 것과 남는 것은 <Link to="/privacy">개인정보처리방침</Link>에 있습니다.
        </p>
      </section>

      <section className="pl-sec">
        <h2>제9조 바뀌거나 멈출 때</h2>
        <p>
          약관이나 서비스가 바뀌거나 끝나면 미리 화면에 알립니다. 이용자에게 불리하게 바뀌면{' '}
          <strong>30일 전에</strong> 알립니다.
        </p>
      </section>

      <section className="pl-sec">
        <h2>제10조 책임과 법</h2>
        <p>
          서비스는 일부러 또는 부주의로 생긴 손해에 법에 따라 책임을 집니다. 이 약관은 대한민국 법을 따릅니다.
        </p>
      </section>
    </>
  );
}
