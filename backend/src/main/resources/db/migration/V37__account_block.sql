-- 처음 로그인한 때. 가입을 끝내지 않고 30일이 지나면 TrashCleaner가 지운다 (docs/17). 전에 만든 줄은 이 파일을 넣은 때부터 센다
ALTER TABLE users ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT now();
-- 관리자가 계정을 정지한 때와 까닭. 정지를 풀면 둘 다 비운다. 까닭은 관리자만 본다
ALTER TABLE users ADD COLUMN blocked_at TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN blocked_reason VARCHAR(200);
ALTER TABLE users ADD CHECK ((blocked_at IS NULL) = (blocked_reason IS NULL));
