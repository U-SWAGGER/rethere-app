import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import type { AdminCheck } from '../api';
import { useAuth } from '../auth';
import { STATES } from '../placeLabels';
import { ANSWERS } from '../review';

const dot = (date: string) => date.replaceAll('-', '.');

// 운영: 리뷰에서 "그대로예요"가 아닌 응답을 보고 장소의 상태를 고친다. 관리자인지는 틀(Admin)에서 본다
export default function AdminChecks() {
  const [checks, setChecks] = useState<AdminCheck[]>();
  const [failed, setFailed] = useState(false);
  const [picked, setPicked] = useState<number>();
  const [message, setMessage] = useState<string>();

  const load = () => {
    setFailed(false);
    return api<AdminCheck[]>('/api/admin/checks').then(setChecks, () => setFailed(true));
  };
  useEffect(() => {
    load();
  }, []);

  const check = checks?.find((c) => c.id === picked) ?? checks?.[0];

  // 같은 장소의 다른 응답에도 바뀐 상태가 보이게 다시 읽는다
  const done = (text: string) => {
    setMessage(text);
    load();
  };

  return (
    <>
      <title>달라진 곳 | Re:There</title>
      {message && (
        <p role="status" className="sub" style={{ marginTop: '18px' }}>
          {message}
        </p>
      )}
      {failed && (
        <div className="empty" role="alert">
          <p className="h3">달라진 곳을 불러오지 못했어요</p>
          <button type="button" className="btn sec2" onClick={load}>
            다시 불러오기
          </button>
        </div>
      )}
      {!failed && checks?.length === 0 && (
        <div className="empty">
          <p className="h3">모두 확인했어요</p>
          <p className="sub">새로 들어오면 여기에 모여요.</p>
        </div>
      )}
      {!failed && check && (
        <div className="adg">
          <div className="box pks" role="group" aria-label={`확인할 응답 ${checks?.length}개`}>
            {checks?.map((c) => (
              <button key={c.id} type="button" className="pk" aria-pressed={c === check} onClick={() => setPicked(c.id)}>
                <span style={{ flex: '1', minWidth: '0' }}>
                  <strong style={{ display: 'block', fontWeight: '600' }}>{c.placeName}</strong>
                  <span className="cap">{ANSWERS[c.answer]}</span>
                </span>
                <span className="cap" style={{ flex: 'none' }}>
                  {dot(c.checkedOn)}
                </span>
              </button>
            ))}
          </div>
          <CheckForm key={`${check.id} ${check.state}`} check={check} onDone={done} />
        </div>
      )}
    </>
  );
}

function CheckForm({ check, onDone }: { check: AdminCheck; onDone: (message: string) => void }) {
  const { openLogin } = useAuth();
  const [state, setState] = useState(check.state);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(false);

  // next가 null이면 그대로 둔다
  const resolve = async (next: AdminCheck['state'] | null) => {
    setSending(true);
    setError(false);
    try {
      await api(`/api/admin/checks/${check.id}/resolve`, 'POST', { state: next });
      onDone(next ? `${check.placeName}: ‘${STATES[next]}’(으)로 바꿨어요.` : `${check.placeName}: 그대로 뒀어요.`);
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 409) return onDone('그사이 다른 관리자가 처리했거나 쓴 사람이 응답을 고쳤어요. 목록을 다시 불러왔어요.');
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setError(true);
      setSending(false);
    }
  };

  return (
    <div className="box adp">
      <h2 className="h2" style={{ fontSize: '23px' }}>
        {check.placeName}
      </h2>
      <dl className="dl" style={{ marginTop: '18px', borderTop: '1px solid var(--line)' }}>
        <dt>지금 상태</dt>
        <dd>{STATES[check.state]}</dd>
        <dt>들어온 응답</dt>
        <dd>
          {ANSWERS[check.answer]}
          {check.note && `: ${check.note}`}
        </dd>
        <dt>방문한 날</dt>
        <dd>{dot(check.checkedOn)}</dd>
        <dt>리뷰의 글</dt>
        <dd style={{ whiteSpace: 'pre-line', overflowWrap: 'anywhere' }}>{check.content ?? '없음'}</dd>
      </dl>
      <span className="lab" id="check-state" style={{ marginTop: '20px' }}>
        바꿀 상태
      </span>
      <div className="chips" role="group" aria-labelledby="check-state">
        {(Object.keys(STATES) as AdminCheck['state'][]).map((s) => (
          <button key={s} type="button" className="chip" aria-pressed={state === s} onClick={() => setState(s)}>
            {STATES[s]}
          </button>
        ))}
      </div>
      <p className="cap" style={{ marginTop: '8px' }}>
        상태를 바꾸면 방문한 날이 마지막 확인일에 반영돼요. 주소는 ‘장소 자료’에서 고쳐요.
      </p>
      {error && (
        <p role="alert" className="bad" style={{ marginTop: '14px' }}>
          처리하지 못했어요. 잠시 뒤에 다시 눌러 주세요.
        </p>
      )}
      <div className="ada">
        <button type="button" className="btn pri" disabled={sending || state === check.state} onClick={() => resolve(state)}>
          상태 바꾸기
        </button>
        <button type="button" className="btn sec2" disabled={sending} onClick={() => resolve(null)}>
          그대로 두기
        </button>
        {check.open && (
          <Link to={`/places/${check.placeId}`} className="txt">
            장소 보기
          </Link>
        )}
      </div>
    </div>
  );
}
