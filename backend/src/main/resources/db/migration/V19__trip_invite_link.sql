-- 초대 링크의 키와 끝나는 때. 여행마다 하나이고, 새로 만들면 이전 것은 끝난다 (docs/02)
-- 보기 링크, 기록 링크의 키와 다르다
ALTER TABLE trips ADD COLUMN invite_key UUID UNIQUE;
ALTER TABLE trips ADD COLUMN invite_expires_at TIMESTAMPTZ;
ALTER TABLE trips ADD CHECK ((invite_key IS NULL) = (invite_expires_at IS NULL));
