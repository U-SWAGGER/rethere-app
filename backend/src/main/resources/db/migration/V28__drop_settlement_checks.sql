-- "송금 완료"와 "받았어요"를 없앤다 [결정, 2026-12-28]. 돈이 오갔는지 우리는 알 수 없다 (docs/02, #163)
-- V11에서 함께 만든 trips.settlement_revision과 트리거는 남긴다. 지출 목록과 정산이 같은 때의 것인지 비교하는 데 쓴다 (docs/18)
-- trip_members의 UNIQUE (trip_id, id)도 남긴다. V20의 외래 키가 쓴다
DROP TABLE settlement_checks;
