// GET /api/notifications. 최근 50개다. title은 여행, 작품, 장소의 이름이나 소식의 제목, actorName은 알림을 일으킨 사람이다
export type Notification = {
  id: number;
  type: 'REVIEW_REQUEST' | 'FRIEND_REQUEST' | 'TRIP_INVITE' | 'TRIP_JOINED' | 'TRIP_EDITED' | 'TRIP_HANDED_OVER' | 'EDIT_REQUESTED' | 'EDIT_APPROVED' | 'ANNIVERSARY' | 'REQUEST_DONE' | 'REQUEST_CLOSED' | 'NEWS' | 'NEWS_AGREED';
  targetId: number;
  title: string | null;
  logKey: string | null; // 리뷰 요청에만 있다
  note: string | null; // note와 path는 새 소식에만 있다
  path: string | null;
  actorName: string | null;
  at: string;
  read: boolean;
};

// GET /api/me/notification-settings. newsAgreedAt은 새 소식을 받겠다고 한 때이고, 받지 않으면 null이다
export type NotificationSettings = { reviewRequest: boolean; tripEdited: boolean; newsAgreedAt: string | null };

// PATCH /api/me/notification-settings. 바꿀 것만 보낸다
export type NotificationChange = { reviewRequest?: boolean; tripEdited?: boolean; news?: boolean };
