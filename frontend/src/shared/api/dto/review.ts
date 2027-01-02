import type { Access, VisitState } from './place';

// 리뷰에서 고르는 지금 모습과 좋았던 점. 화면의 글자는 entities/review에 있다
export type Answer = 'SAME' | 'CHANGED' | 'GONE' | 'WRONG_LOCATION' | 'OTHER';

export type Tag = 'EASY_TO_FIND' | 'EASY_PARKING' | 'GOOD_PHOTOS' | 'GOOD_MOOD';

// GET /api/places/{id}/reviews?page=. 최근에 방문한 것부터 10개씩이다. answers는 고른 사람이 있는 것만 있다.
// mine은 내가 쓴 리뷰인지다. 로그인하지 않았으면 모두 false다
export type PlaceReviews = {
  total: number;
  average: number | null;
  answers: Partial<Record<Answer, number>>;
  items: {
    id: number;
    nickname: string;
    visitedOn: string;
    rating: number;
    status: Answer | null;
    works: string[];
    tags: Tag[];
    content: string | null;
    edited: boolean;
    mine: boolean;
    photos: number[]; // GET /api/photos/{번호}
  }[];
};

// GET /api/me/reviews. 최근에 방문한 것부터다. place가 null이면 나중에 숨긴 곳이라 이름도 작품도 오지 않는다.
// 위치를 공개하지 않는 곳은 좌표가 null이다
export type MyReview = {
  id: number;
  visitedOn: string;
  rating: number;
  status: Answer | null;
  statusNote: string | null;
  content: string | null;
  noWork: boolean;
  tags: Tag[];
  edited: boolean;
  place: {
    placeId: number;
    name: string;
    visitState: VisitState;
    access: Access;
    latitude: number | null;
    longitude: number | null;
  } | null;
  works: { id: number; title: string }[];
  photos: number[];
};

// 신고와 고치기 요청의 이유. 화면의 글자는 report.ts에 있다
export type ReviewReason = 'NOT_VISITED' | 'FACE' | 'AD' | 'OTHER';

export type PlaceReason = 'GONE' | 'NO_ENTRY' | 'WRONG_LOCATION' | 'WRONG_CLOSED_DAYS' | 'WRONG_WORK';
