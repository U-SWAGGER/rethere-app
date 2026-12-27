-- 친구 초대가 끝나는 때 (docs/02). 친구를 골라 불렀을 때만 있다. 초대 링크가 끝나는 때(trips)와 따로다
-- 수락했거나 취소한 뒤에는 쓰지 않는다. 상태가 INVITED일 때만 본다
ALTER TABLE trip_members ADD COLUMN invited_until TIMESTAMPTZ;
