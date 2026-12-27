-- 일정을 마지막으로 고친 사람과 시각 (docs/02, docs/04). 만든 뒤에 고치지 않았으면 비어 있다
-- 사용자가 아니라 일행을 가리킨다. 나가거나 탈퇴해도 일행의 줄은 남는다. 다른 여행의 일행은 넣을 수 없다
ALTER TABLE trips ADD COLUMN updated_by INTEGER;
ALTER TABLE trips ADD COLUMN updated_at TIMESTAMPTZ;
ALTER TABLE trips ADD FOREIGN KEY (id, updated_by) REFERENCES trip_members (trip_id, id);
ALTER TABLE trips ADD CHECK ((updated_by IS NULL) = (updated_at IS NULL));
