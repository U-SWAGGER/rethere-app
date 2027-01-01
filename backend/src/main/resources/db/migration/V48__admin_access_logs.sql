-- 관리자의 접속 기록. 누가, 언제, 어디서, 누구의 정보를, 무엇을 했는지 남긴다 (#281, docs/22 6장)
CREATE TABLE admin_access_logs (
  id BIGINT GENERATED ALWAYS AS IDENTITY,
  -- 관리자의 회원 번호. 탈퇴해도 남아야 해서 외래 키를 걸지 않는다
  admin_id INTEGER NOT NULL,
  accessed_at TIMESTAMPTZ NOT NULL,
  ip VARCHAR(64) NOT NULL,
  -- "GET /api/admin/users"처럼 메서드와 주소의 틀. 로그인과 로그아웃은 글로 적는다. 찾은 말은 적지 않는다
  action VARCHAR(100) NOT NULL,
  -- 정보를 보거나 처리한 회원의 번호. 요청마다 비어 있거나 주소에 적힌 번호로 한 줄이 먼저 남고, 답에 나온 회원마다 한 줄이 더 남는다.
  -- 탈퇴해도 남아야 해서 외래 키를 걸지 않는다
  member_id INTEGER,
  PRIMARY KEY (id)
);
CREATE INDEX admin_access_logs_accessed_at_idx ON admin_access_logs (accessed_at);

-- 실수나 잘못 만든 코드가 기록을 고치거나 일찍 지우지 못하게 한다. 1년은 안전성 확보조치 기준 제8조 1항이다
CREATE FUNCTION keep_admin_access_logs() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' AND OLD.accessed_at <= now() - interval '1 year' THEN
    RETURN OLD;
  END IF;
  RAISE EXCEPTION '관리자의 접속 기록은 고치거나 1년이 지나기 전에 지울 수 없다';
END;
$$;
CREATE TRIGGER admin_access_logs_keep BEFORE UPDATE OR DELETE ON admin_access_logs
  FOR EACH ROW EXECUTE FUNCTION keep_admin_access_logs();
CREATE TRIGGER admin_access_logs_no_truncate BEFORE TRUNCATE ON admin_access_logs
  FOR EACH STATEMENT EXECUTE FUNCTION keep_admin_access_logs();
