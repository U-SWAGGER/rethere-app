-- 지금 날짜의 휴무일, 사유지, 통제 경고를 보고 그대로 두기로 했는지. 여행의 가는 날이 바뀌면 다시 거짓이 된다 (#27)
ALTER TABLE trip_places ADD COLUMN warning_checked BOOLEAN NOT NULL DEFAULT false;
