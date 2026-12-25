-- 친구 코드는 가입을 끝낼 때 서버가 만든다. 친구를 찾는 유일한 방법이라 겹치면 안 된다 (docs/04)
ALTER TABLE users ADD COLUMN friend_code VARCHAR(8) UNIQUE;
ALTER TABLE users ADD CHECK (joined_at IS NULL OR friend_code IS NOT NULL);

-- 무엇에 언제 동의했는지. 어느 약관인지는 동의한 때와 약관의 시행일로 안다
CREATE TABLE user_consents (
  user_id INTEGER NOT NULL REFERENCES users (id),
  item VARCHAR(20) NOT NULL CHECK (item IN ('AGE_14', 'TERMS', 'PRIVACY')),
  agreed_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (user_id, item)
);
