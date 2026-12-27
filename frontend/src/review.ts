// 리뷰 쓰기에서 고르는 것. 서버에 보내는 값과 화면의 글자다
export const ANSWERS = {
  SAME: '그대로예요',
  CHANGED: '달라졌어요',
  GONE: '없어졌어요',
  WRONG_LOCATION: '위치가 잘못됐어요',
  OTHER: '기타',
};
export type Answer = keyof typeof ANSWERS;

export const TAGS = {
  EASY_TO_FIND: '찾아가기 쉬워요',
  EASY_PARKING: '주차가 편해요',
  GOOD_PHOTOS: '사진 찍기 좋아요',
  GOOD_MOOD: '분위기가 좋아요',
};
export type Tag = keyof typeof TAGS;

/** 처음에 보여주는 작품 수. 나머지는 찾아서 고른다 (docs/11) */
export const WORKS_SHOWN = 5;

const squash = (text: string) => text.replace(/\s/g, '').toLowerCase();

/** 고를 수 있게 보여줄 작품. 이미 고른 것은 찾는 말과 상관없이 늘 보인다 */
export function worksToShow<W extends { id: number; title: string }>(works: W[], picked: number[], q: string): W[] {
  const word = squash(q);
  return works.filter(
    (w, i) => picked.includes(w.id) || (word ? squash(w.title).includes(word) : i < WORKS_SHOWN),
  );
}

export type Draft = {
  visitedOn: string;
  workIds: number[];
  noWork: boolean;
  rating: number;
  status: Answer | '';
  statusNote: string;
};

/** 아직 고르지 않은 것의 이름. 비어 있으면 보낼 수 있다. 서버도 다시 확인한다 */
export function missing(d: Draft, today: string): string[] {
  return [
    (!d.visitedOn || d.visitedOn > today) && '다녀온 날짜',
    !d.noWork && !d.workIds.length && '보고 온 작품',
    !d.rating && '만족도',
    !d.status && '지금 모습',
    d.status === 'OTHER' && !d.statusNote.trim() && '기타에 적을 한 줄',
  ].filter((x) => x !== false);
}
