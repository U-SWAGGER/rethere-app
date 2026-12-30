-- 닉네임이 같은 사람을 구분하는 태그(#226). 예: 민지 #K7M2QX. 닉네임을 바꿔도 그대로다 (docs/02)
-- 일행에게도 보이는 값이다. 본인만 아는 친구 코드로 만들지 않는다
ALTER TABLE users ADD COLUMN tag VARCHAR(6) UNIQUE;

-- 이미 가입한 회원에게도 넣는다. 가입할 때 서버가 만드는 것(SignupController)과 같은 글자를 쓴다
DO $$
DECLARE
  letters CONSTANT TEXT := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  member INTEGER;
  new_tag TEXT;
BEGIN
  FOR member IN SELECT id FROM users WHERE joined_at IS NOT NULL LOOP
    LOOP
      SELECT string_agg(substr(letters, 1 + floor(random() * 32)::int, 1), '') INTO new_tag FROM generate_series(1, 6);
      EXIT WHEN NOT EXISTS (SELECT 1 FROM users WHERE tag = new_tag);
    END LOOP;
    UPDATE users SET tag = new_tag WHERE id = member;
  END LOOP;
END $$;

ALTER TABLE users ADD CHECK (joined_at IS NULL OR tag IS NOT NULL);
-- 헷갈리는 0, O, 1, I는 쓰지 않는다
ALTER TABLE users ADD CHECK (tag ~ '^[A-HJ-NP-Z2-9]{6}$');
