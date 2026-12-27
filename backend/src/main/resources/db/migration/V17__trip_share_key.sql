-- 보기 링크의 키. 만든 사람이 처음 보낼 때 생기고 바뀌지 않는다. 끄는 기능은 없다 (docs/02)
-- 초대 링크, 기록 링크의 키와 다르다
ALTER TABLE trips ADD COLUMN share_key UUID UNIQUE;
