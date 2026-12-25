-- 핀에 나오는 작품의 순서를 정할 때 쓴다 (docs/11). 모르면 비워 두고 맨 뒤로 보낸다.
ALTER TABLE works ADD COLUMN yearly_views INTEGER CHECK (yearly_views >= 0);
COMMENT ON COLUMN works.yearly_views IS '한국어 위키백과의 최근 1년 조회 수';
