-- 네이버 지도를 쓰면 이용 정보가 네이버에 전달된다는 동의(#14). 가입할 때 받는 셋과 달리 없어도 된다
ALTER TABLE user_consents DROP CONSTRAINT user_consents_item_check;
ALTER TABLE user_consents ADD CONSTRAINT user_consents_item_check
  CHECK (item IN ('AGE_14', 'TERMS', 'PRIVACY', 'NAVER_MAP'));
