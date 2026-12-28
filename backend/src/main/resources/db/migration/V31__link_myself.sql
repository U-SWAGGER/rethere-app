-- 본인이 이름을 골라 연동하기 (docs/02 "가입하지 않은 일행"). 그 이름으로 낸 지출이 있으면 만든 사람이 확인할 때까지 여기에 적어 둔다.
-- 연동을 부탁한 사람의 줄에 이름만 적은 줄의 번호를 적는다. 그 이름이 누구와든 이어져 없어지면 부탁도 없어진다
ALTER TABLE trip_members ADD COLUMN link_to_id INTEGER;
ALTER TABLE trip_members ADD FOREIGN KEY (trip_id, link_to_id) REFERENCES trip_members (trip_id, id)
  ON DELETE SET NULL (link_to_id);
