// 신고와 고치기 요청에서 고르는 이유. 서버에 보내는 값과 화면의 글자다
export const REVIEW_REASONS = {
  NOT_VISITED: '가지 않고 쓴 것 같아요',
  FACE: '사람 얼굴이 보여요',
  AD: '광고예요',
  OTHER: '그 밖에',
};
export type ReviewReason = keyof typeof REVIEW_REASONS;

export const PLACE_REASONS = {
  GONE: '없어졌어요',
  NO_ENTRY: '들어갈 수 없어요',
  WRONG_LOCATION: '위치가 달라요',
  WRONG_CLOSED_DAYS: '쉬는 날이 달라요',
  WRONG_WORK: '작품이 달라요',
};
export type PlaceReason = keyof typeof PLACE_REASONS;
