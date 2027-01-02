-- 로그인하지 않은 사람이 연 화면을 하루, 화면의 종류, 들어온 채널마다 센 수 (#266).
-- 누구인지 알 수 있는 값(쿠키, 방문자 번호, IP)은 두지 않는다 [결정, 2027-01-02]
CREATE TABLE guest_visits (
  -- 한국 날짜
  day DATE NOT NULL,
  screen VARCHAR(20) NOT NULL,
  -- 꼬리표가 붙은 링크로 들어온 첫 화면에만 채널이 있다. 나머지는 NONE이다
  channel VARCHAR(20) NOT NULL,
  visits INTEGER NOT NULL CHECK (visits > 0),
  PRIMARY KEY (day, screen, channel)
);

-- 채널마다 가입한 수. 누가 어디서 왔는지 짐작하지 못하게 하루가 아니라 일주일로 묶고, 회원과 잇지 않는다
CREATE TABLE signup_counts (
  -- 한국 시각으로 그 주의 월요일
  week DATE NOT NULL CHECK (extract(isodow FROM week) = 1),
  -- 이용 기록 분석에 동의하지 않았거나 꼬리표가 없으면 UNKNOWN이다
  channel VARCHAR(20) NOT NULL,
  signups INTEGER NOT NULL CHECK (signups > 0),
  PRIMARY KEY (week, channel)
);
