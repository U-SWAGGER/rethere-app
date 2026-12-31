import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { useSearchParams } from 'react-router';
import { api, ApiError } from '../api';
import type { AdminUser } from '../api';
import { useAuth } from '../auth';
import AskDialog from '../components/AskDialog';
import { ago, until } from '../dates';

const REASON_MAX = 200;

// 운영: 계정을 정지하고, 풀고, 지운다. 찾는 말이 없으면 정지한 계정이 나온다. 관리자인지는 틀(Admin)에서 본다
export default function AdminUsers() {
  // 리뷰 신고에서 쓴 사람의 번호를 달고 들어온다
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const [text, setText] = useState(q);
  const [users, setUsers] = useState<AdminUser[]>();
  const [failed, setFailed] = useState(false);
  const [picked, setPicked] = useState<number>();
  const [message, setMessage] = useState<string>();
  const [tries, setTries] = useState(0);

  useEffect(() => {
    let open = true;
    setText(q);
    setFailed(false);
    api<AdminUser[]>(`/api/admin/users?q=${encodeURIComponent(q)}`).then(
      (found) => open && setUsers(found),
      () => open && setFailed(true),
    );
    return () => {
      open = false;
    };
  }, [q, tries]);

  const search = (e: FormEvent) => {
    e.preventDefault();
    setMessage(undefined);
    setParams(text.trim() ? { q: text.trim() } : {});
  };

  const done = (result: string) => {
    setMessage(result);
    setTries((n) => n + 1);
  };

  const user = users?.find((u) => u.id === picked) ?? users?.[0];

  return (
    <>
      <title>계정 | Re:There</title>
      <form onSubmit={search} style={{ marginTop: '20px', display: 'flex', gap: '8px', maxWidth: '520px' }}>
        <input
          className="fld"
          aria-label="계정 찾기"
          placeholder="이름이나 계정 번호"
          maxLength={20}
          autoComplete="off"
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
        <button type="submit" className="btn sec2" style={{ flex: 'none' }}>
          찾기
        </button>
      </form>
      <p className="cap" style={{ marginTop: '8px' }}>
        비워 두고 찾으면 정지한 계정이 나와요.
      </p>
      {message && (
        <p role="status" className="sub" style={{ marginTop: '18px' }}>
          {message}
        </p>
      )}
      {failed && (
        <div className="empty" role="alert">
          <p className="h3">계정을 불러오지 못했어요</p>
          <button type="button" className="btn sec2" onClick={() => setTries((n) => n + 1)}>
            다시 불러오기
          </button>
        </div>
      )}
      {!failed && users?.length === 0 && (
        <div className="empty">
          <p className="h3">{q ? '찾는 계정이 없어요' : '정지한 계정이 없어요'}</p>
        </div>
      )}
      {!failed && user && (
        <div className="adg">
          <div className="box pks" role="group" aria-label={`계정 ${users?.length}개`}>
            {users?.map((u) => (
              <button key={u.id} type="button" className="pk" aria-pressed={u === user} onClick={() => setPicked(u.id)}>
                <span style={{ flex: '1', minWidth: '0' }}>
                  <strong style={{ display: 'block', fontWeight: '600', overflowWrap: 'anywhere' }}>{u.nickname}</strong>
                  <span className="cap">{u.id}</span>
                </span>
                {u.blockedAt && (
                  <span className="cap" style={{ flex: 'none' }}>
                    정지
                  </span>
                )}
              </button>
            ))}
          </div>
          <UserForm key={`${user.id} ${user.blockedAt}`} user={user} onDone={done} />
        </div>
      )}
    </>
  );
}

function UserForm({ user, onDone }: { user: AdminUser; onDone: (message: string) => void }) {
  const { openLogin } = useAuth();
  const [reason, setReason] = useState('');
  const [asking, setAsking] = useState<'block' | 'delete'>();
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');

  const send = async () => {
    const deleting = asking === 'delete';
    setAsking(undefined);
    setSending(true);
    setError('');
    try {
      if (deleting) await api(`/api/admin/users/${user.id}`, 'DELETE');
      else if (user.blockedAt) await api(`/api/admin/users/${user.id}/unblock`, 'POST');
      else await api(`/api/admin/users/${user.id}/block`, 'POST', { reason });
      onDone(`${user.nickname}: ${deleting ? '계정을 지웠어요.' : user.blockedAt ? '정지를 풀었어요.' : '계정을 정지했어요.'}`);
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 409 || status === 404) onDone('그사이 바뀌었거나 탈퇴한 계정이에요. 다시 불러왔어요.');
      else if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setError('쓸 수 없는 글자가 있어요. 까닭을 다시 적어 주세요.');
      else setError('처리하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
      setSending(false);
    }
  };

  const ask = () => {
    if (!user.blockedAt && !reason.trim()) return setError('정지하는 까닭을 적어 주세요.');
    setError('');
    setAsking('block');
  };

  return (
    <div className="box adp">
      <h2 className="h2" style={{ fontSize: '23px', overflowWrap: 'anywhere' }}>
        {user.nickname}
      </h2>
      <dl className="dl" style={{ marginTop: '18px', borderTop: '1px solid var(--line)' }}>
        <dt>계정 번호</dt>
        <dd>{user.id}</dd>
        <dt>가입한 때</dt>
        <dd>{ago(user.joinedAt)}</dd>
        <dt>상태</dt>
        <dd>{user.blockedAt ? `${until(user.blockedAt)}에 정지` : user.admin ? '관리자' : '이용 중'}</dd>
        {user.blockedAt && (
          <>
            <dt>정지한 까닭</dt>
            <dd style={{ overflowWrap: 'anywhere' }}>{user.blockedReason}</dd>
          </>
        )}
      </dl>
      {user.admin ? (
        <p className="cap" style={{ marginTop: '14px' }}>
          관리자 계정은 정지할 수 없어요.
        </p>
      ) : (
        <>
          {!user.blockedAt && (
            <div style={{ marginTop: '18px' }}>
              <label className="lab" htmlFor="block-reason">
                정지하는 까닭 <span className="cap">관리자만 봐요</span>
              </label>
              <input
                id="block-reason"
                className="fld"
                maxLength={REASON_MAX}
                autoComplete="off"
                placeholder="예: 신고된 광고 리뷰를 세 번 씀"
                value={reason}
                onChange={(e) => setReason(e.target.value)}
              />
            </div>
          )}
          {error && (
            <p role="alert" className="bad" style={{ marginTop: '14px' }}>
              {error}
            </p>
          )}
          <div className="ada">
            <button type="button" className="btn pri" disabled={sending} onClick={ask}>
              {user.blockedAt ? '정지 풀기' : '계정 정지'}
            </button>
            {user.blockedAt && (
              <button type="button" className="btn sec2" disabled={sending} onClick={() => setAsking('delete')}>
                계정 지우기
              </button>
            )}
          </div>
        </>
      )}
      {asking === 'delete' && (
        <AskDialog
          title="이 계정을 지울까요?"
          text="되돌릴 수 없어요. 본인이 탈퇴한 것처럼 리뷰와 사진, 혼자 쓰던 여행까지 지워져요."
          yes="지우기"
          onYes={send}
          onClose={() => setAsking(undefined)}
        />
      )}
      {asking === 'block' && (
        <AskDialog
          title={user.blockedAt ? '정지를 풀까요?' : '이 계정을 정지할까요?'}
          text={
            user.blockedAt
              ? '바로 다시 로그인해서 쓸 수 있어요. 적어 둔 까닭은 지워져요.'
              : '풀어 줄 때까지 로그인할 수 없어요. 이미 쓴 리뷰는 남으니 신고에서 따로 지워 주세요.'
          }
          yes={user.blockedAt ? '풀기' : '정지하기'}
          onYes={send}
          onClose={() => setAsking(undefined)}
        />
      )}
    </div>
  );
}
