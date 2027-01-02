import type { ComponentType, ReactNode } from 'react';
import { Prose } from '@/shared/ui';
import { PrivacyText, TermsText } from '@/widgets/legal';
import type { Agreement } from '../model/agreements';

// 지도에 전달되는 정보. 지도 자리에서 물을 때와 같은 내용이다 (MapBox)
const MapText = () => (
  <Prose>
    <div>
      <p>
        지도를 열면 IP 주소, 브라우저 정보, 지도에서 본 위치가{' '}
        <strong>네이버 클라우드 주식회사와 네이버 주식회사에 전달됩니다.</strong> 두 회사는 지도를 운영하고 품질을 높이는 데
        씁니다. 얼마나 보관하는지는 네이버의 지도 약관에 적혀 있지 않습니다.
      </p>
      <p>
        동의하지 않아도 가입할 수 있고 장소 정보는 모두 볼 수 있습니다. 나중에 지도를 열 때 동의하거나, 지도에 있는 “지도
        동의 취소”로 언제든 거둘 수 있습니다.
      </p>
    </div>
  </Prose>
);

type Words = {
  text: string;
  /** 전문이 있으면 창으로 보여준다 */
  full?: { title: string; Text: ComponentType };
  note?: ReactNode;
};

// 개인정보에는 받는 정보, 쓰는 곳, 보관 기간을 그 자리에서 함께 알린다 (docs/17 5장)
export const WORDS: Record<Agreement, Words> = {
  ageOver14: { text: '만 14세 이상이에요' },
  terms: { text: '이용약관 동의', full: { title: '이용약관', Text: TermsText } },
  privacy: {
    text: '개인정보 수집과 이용 동의',
    full: { title: '개인정보 처리방침', Text: PrivacyText },
    note: (
      <>
        로그인한 회사와 회원 번호, 이름(별명)을 본인 확인과 계정 관리에 쓰고, <strong>탈퇴할 때까지 보관</strong>해요.
      </>
    ),
  },
  map: {
    text: '네이버 지도 이용 동의',
    full: { title: '네이버 지도 이용 동의', Text: MapText },
    note: '지도를 볼 때 이용 정보가 네이버에 전달돼요. 동의하지 않아도 가입할 수 있어요.',
  },
  news: {
    text: '새 소식 받기 (광고)',
    note: '새 작품이나 이벤트 소식을 알림함으로 보내 드려요. 동의한 때는 끄거나 탈퇴할 때까지 보관하고, 내 정보에서 언제든 끌 수 있어요. 동의하지 않아도 가입할 수 있어요.',
  },
  usage: {
    text: '이용 기록 분석',
    note: '어느 화면을 몇 번 열었는지 수만 세서 서비스를 고치는 데 써요. 누가 봤는지는 남기지 않고 90일 뒤에 지워요. 스레드나 인스타그램처럼 어디에서 왔는지도 일주일 동안 가입한 수에만 더해요. 동의한 때는 끄거나 탈퇴할 때까지 보관하고, 내 정보에서 언제든 끌 수 있어요. 동의하지 않아도 가입할 수 있어요.',
  },
};
