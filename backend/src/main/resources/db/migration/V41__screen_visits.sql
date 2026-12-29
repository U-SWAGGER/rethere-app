-- 이용 기록 분석(#199)에 동의한 것. 네이버 지도와 같이 없어도 가입된다
ALTER TABLE user_consents DROP CONSTRAINT user_consents_item_check;
ALTER TABLE user_consents ADD CONSTRAINT user_consents_item_check
  CHECK (item IN ('AGE_14', 'TERMS', 'PRIVACY', 'NAVER_MAP', 'USAGE'));

-- 동의한 사람이 연 화면을 하루와 화면 종류마다 센 수. 누가 봤는지, 어느 주소였는지는 두지 않는다
CREATE TABLE screen_visits (
  -- 한국 날짜
  day DATE NOT NULL,
  screen VARCHAR(20) NOT NULL,
  visits INTEGER NOT NULL CHECK (visits > 0),
  PRIMARY KEY (day, screen)
);
