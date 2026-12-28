-- 받을 알림(#42). 줄이 없으면 모두 받는다
CREATE TABLE notification_settings (
  user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  review_request BOOLEAN NOT NULL DEFAULT true,
  trip_edited BOOLEAN NOT NULL DEFAULT true,
  PRIMARY KEY (user_id)
);
