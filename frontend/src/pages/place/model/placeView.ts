import type { PlaceDetail } from '@/shared/api';

// 데이터의 유형을 화면의 글자로 바꾼다. 확인 표시의 비공식(관리자가 확인한 곳)과 헷갈리지 않게 비공식이라고 적지 않는다
const SOURCE: Record<string, string> = { 공식: '공식 자료', 비공식: '그 밖의 자료' };

/** 이 장소에서 할 수 있는 것. 서버도 다시 확인한다 */
export const can = ({ addable, locationOpen, visitState }: Pick<PlaceDetail, 'addable' | 'locationOpen' | 'visitState'>) => {
  const there = visitState !== 'GONE';
  return {
    /** 여행에 담기 */
    add: addable && there,
    /** 길찾기, 주차장, 쉬는 날과 출입, 리뷰. 위치를 공개하지 않는 곳은 글로 위치가 드러날 수 있다 */
    visit: locationOpen && there,
  };
};

/** 출입. 모르면 확인 중이다 */
export const accessText = ({ access }: PlaceDetail['status']) => (access === '모름' ? '확인 중' : access);

/** 촬영지라는 근거. 작품이 여러 편이면 어느 작품의 근거인지 적는다. 기사의 제목이나 문장은 옮기지 않는다 */
export const sourcesOf = (works: Pick<PlaceDetail['works'][number], 'title' | 'sources'>[]) =>
  works.flatMap((w) =>
    w.sources.map((s) => ({
      url: s.url,
      label: works.length > 1 ? w.title : '촬영지 근거',
      text: [SOURCE[s.type] ?? s.type, s.publishedOn].filter(Boolean).join(' · '),
    })),
  );
