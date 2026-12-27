-- 담아온 여행이면 원본 여행의 번호 (docs/04). 원본은 나중에 지워졌을 수 있다
-- 외래 키를 걸지 않는다. 걸면 원본을 지우거나 탈퇴할 때 남의 여행까지 잠근다
ALTER TABLE trips ADD COLUMN source_trip_id INTEGER;
