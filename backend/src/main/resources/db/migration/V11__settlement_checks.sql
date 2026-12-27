-- 송금 확인. 실제로 돈이 오갔는지는 알 수 없다. 보낼 사람과 받을 사람이 누른 것만 적는다. 계좌는 저장하지 않는다 (docs/02, docs/18)

-- 정산 결과가 달라질 수 있는 것이 바뀔 때마다 1씩 오른다. 송금 확인은 누를 때의 버전에서만 맞다.
-- 금액만 비교하면, 바뀌었다가 처음 금액으로 돌아왔을 때 예전 확인이 다시 살아난다
ALTER TABLE trips ADD COLUMN settlement_revision BIGINT NOT NULL DEFAULT 0;

-- 버전을 바꾸는 기능이 여러 곳에 있어서(#29, #30, #33, #44) 하나라도 빠뜨리지 않게 DB가 올린다.
-- 되돌린 트랜잭션에서는 버전도 되돌아간다. 여행을 완전히 지울 때는 고칠 여행이 없어서 아무 일도 하지 않는다
CREATE FUNCTION bump_settlement_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  UPDATE trips SET settlement_revision = settlement_revision + 1 WHERE id IN (NEW.trip_id, OLD.trip_id);
  RETURN NULL;
END $$;

CREATE TRIGGER expenses_settlement_added AFTER INSERT OR DELETE ON expenses
  FOR EACH ROW EXECUTE FUNCTION bump_settlement_revision();
-- 항목, 날짜, 메모만 고치면 올리지 않는다. 지출이나 일행을 다른 여행으로 옮기는 기능은 없지만, SQL로 옮기면 두 여행 모두 올린다
CREATE TRIGGER expenses_settlement_changed AFTER UPDATE ON expenses FOR EACH ROW
  WHEN ((OLD.trip_id, OLD.amount, OLD.payer_id) IS DISTINCT FROM (NEW.trip_id, NEW.amount, NEW.payer_id))
  EXECUTE FUNCTION bump_settlement_revision();

-- 정산에 넣는 일행의 조건은 ExpenseController.IN_SETTLEMENT와 같아야 한다. 같은지는 시험이 확인한다.
-- 나가거나 탈퇴해도 계속 나누므로 올리지 않는다
CREATE TRIGGER trip_members_settlement_added AFTER INSERT ON trip_members FOR EACH ROW
  WHEN (NEW.status <> 'INVITED' AND NEW.in_settlement) EXECUTE FUNCTION bump_settlement_revision();
CREATE TRIGGER trip_members_settlement_removed AFTER DELETE ON trip_members FOR EACH ROW
  WHEN (OLD.status <> 'INVITED' AND OLD.in_settlement) EXECUTE FUNCTION bump_settlement_revision();
CREATE TRIGGER trip_members_settlement_changed AFTER UPDATE ON trip_members FOR EACH ROW
  WHEN ((OLD.trip_id, OLD.status <> 'INVITED' AND OLD.in_settlement)
    IS DISTINCT FROM (NEW.trip_id, NEW.status <> 'INVITED' AND NEW.in_settlement))
  EXECUTE FUNCTION bump_settlement_revision();

-- 아래 외래 키가 여행과 일행을 함께 가리키려면 필요하다. 다른 여행의 일행을 넣을 수 없게 한다
ALTER TABLE trip_members ADD UNIQUE (trip_id, id);

CREATE TABLE settlement_checks (
  trip_id INTEGER NOT NULL REFERENCES trips (id) ON DELETE CASCADE,
  -- 보낼 사람과 받을 사람. SENT는 보낼 사람만, RECEIVED는 받을 사람만 누르므로 누른 사람을 따로 적지 않는다
  from_id INTEGER NOT NULL,
  to_id INTEGER NOT NULL,
  type VARCHAR(10) NOT NULL CHECK (type IN ('SENT', 'RECEIVED')),
  -- 누를 때 화면에서 본 금액과 정산 버전
  amount BIGINT NOT NULL CHECK (amount > 0),
  revision BIGINT NOT NULL,
  checked_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (trip_id, from_id, to_id, type),
  FOREIGN KEY (trip_id, from_id) REFERENCES trip_members (trip_id, id),
  FOREIGN KEY (trip_id, to_id) REFERENCES trip_members (trip_id, id),
  CHECK (from_id <> to_id)
);
