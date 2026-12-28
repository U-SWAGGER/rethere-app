-- 2026-12-28에 정한 것 (docs/02, docs/04)

-- 나가거나 내보내진 때. 이때부터 3일 동안만 여행 기록의 링크가 열린다. 다시 들어오면 비운다.
-- 이 칸이 생기기 전에 나간 사람은 비어 있고, 지금처럼 닫혀 있다
ALTER TABLE trip_members ADD COLUMN left_at TIMESTAMPTZ;

-- TRIP_EDITED(일행이 일정을 고침), TRIP_HANDED_OVER(만든 사람이 탈퇴해서 여행을 이어받음)를 더한다. 대상은 모두 여행이다
ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
  'REVIEW_REQUEST', 'FRIEND_REQUEST', 'TRIP_INVITE', 'TRIP_JOINED', 'TRIP_EDITED', 'TRIP_HANDED_OVER', 'ANNIVERSARY'));
