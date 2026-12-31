// GET /api/requests. 찾는 중인 요청만 있다. mine은 나도 기다리는지다
export type OpenRequest = {
  id: number;
  workTitle: string;
  episode: string | null;
  scene: string;
  waiting: number;
  mine: boolean;
};

// GET /api/me/requests. 올린 장소를 그 뒤에 숨겼으면 DONE이어도 placeId가 null이다
export type MyRequest = {
  id: number;
  workTitle: string;
  episode: string | null;
  scene: string;
  status: 'WAITING' | 'SEARCHING' | 'DONE' | 'CLOSED';
  closeReason: 'NOT_FOUND' | 'HOME' | null;
  placeId: number | null;
  requestedAt: string;
};
