-- 고유 코드로 일행 부르기 (#224, docs/02). 초대 링크(trips의 invite_key, invite_expires_at)는 더는 쓰지 않는다. 값은 지우지 않았다

-- 고유 코드로 부른 횟수. 한국 날짜로 하루씩 센다. 한 사람에 한 줄이고, 날이 바뀌면 처음부터 다시 센다
CREATE TABLE invite_counts (
  user_id INTEGER PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
  day DATE NOT NULL,
  -- 초대를 보낸 횟수와 없는 코드를 적은 횟수
  sent INTEGER NOT NULL CHECK (sent >= 0),
  missed INTEGER NOT NULL CHECK (missed >= 0)
);

-- 나갔지만 정산에 남은 사람을 다시 부른 초대가 끝나는 때. 상태를 INVITED로 바꾸면 정산 인원이 줄어서 LEFT인 채로 여기에 적는다.
-- 수락하거나, 취소하거나, 정산에서 빼면 비운다
ALTER TABLE trip_members ADD COLUMN reinvited_until TIMESTAMPTZ;
