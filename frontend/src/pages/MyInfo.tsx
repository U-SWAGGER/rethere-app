import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { api, ApiError, PROVIDER } from '../api';
import type { Friends } from '../api';
import { useAuth, useMember } from '../auth';
import MyRequests from '../components/MyRequests';
import NotificationSettings from '../components/NotificationSettings';
import QuitDialog from '../components/QuitDialog';
import UsageSettings from '../components/UsageSettings';

// 내 정보
export default function MyInfo() {
  const me = useMember();
  const { reload, openLogin, logout } = useAuth();
  const navigate = useNavigate();
  const [name, setName] = useState<string>(); // 고치는 중일 때만 값이 있다
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();

  const [quitting, setQuitting] = useState(false);
  const [friends, setFriends] = useState<Friends['list']>();
  const memberId = me?.id;

  // 친구 수를 못 읽어도 내 정보는 쓸 수 있다
  useEffect(() => {
    if (memberId !== undefined) api<Friends>('/api/friends').then((f) => setFriends(f.list), () => {});
  }, [memberId]);

  if (!me) return null;

  const count = (state: string) => friends?.filter((f) => f.state === state).length ?? 0;

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (!name?.trim()) return setMessage({ text: '이름을 적어 주세요.', error: true });
    setSaving(true);
    try {
      await api('/api/me', 'PATCH', { nickname: name });
      await reload();
      setName(undefined);
      setMessage({ text: '이름을 바꿨어요.' });
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setMessage({ text: '쓸 수 없는 이름이에요. 다른 이름을 적어 주세요.', error: true });
      else setMessage({ text: '바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
    } finally {
      setSaving(false);
    }
  };

  const leave = () =>
    logout().then(
      () => navigate('/'),
      () => setMessage({ text: '로그아웃하지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true }),
    );

  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>내 정보 | Re:There</title>
      <meta name="robots" content="noindex" />
      <h1 className="h1">내 정보</h1>
      <div className="meg">
        <section>
          <h2 className="h2" style={{ fontSize: '23px' }}>
            프로필
          </h2>
          <div className="mer">
            <span className="sub">이름</span>
            {name === undefined ? (
              <>
                <strong style={{ flex: '1', fontWeight: '600' }}>{me.nickname}</strong>
                <button
                  type="button"
                  className="txt"
                  style={{ fontSize: '15px' }}
                  aria-label="이름 고치기"
                  onClick={() => {
                    setName(me.nickname ?? '');
                    setMessage(undefined);
                  }}
                >
                  고치기
                </button>
              </>
            ) : (
              <form style={{ flex: '1', minWidth: '0', display: 'flex', gap: '8px' }} onSubmit={save} noValidate>
                <input
                  className="fld"
                  aria-label="이름"
                  maxLength={12}
                  autoComplete="nickname"
                  autoFocus
                  value={name}
                  onChange={(e) => {
                    setName(e.target.value);
                    setMessage(undefined);
                  }}
                />
                <button className="btn sec2" type="submit" disabled={saving}>
                  저장
                </button>
              </form>
            )}
          </div>
          <div className="mer">
            <span className="sub">로그인</span>
            <strong style={{ flex: '1', fontWeight: '600' }}>
              {me.providers.map((p) => PROVIDER[p]).join(', ')} 계정
            </strong>
            <button type="button" className="txt" style={{ fontSize: '15px' }} onClick={leave}>
              로그아웃
            </button>
          </div>
          {message && (
            <p role={message.error ? 'alert' : 'status'} className={message.error ? 'bad' : 'sub'}>
              {message.text}
            </p>
          )}
        </section>
        <NotificationSettings />
        <MyRequests />
        <UsageSettings />
        <section className="mew">
          <h2 className="h2" style={{ fontSize: '23px' }}>
            친구
          </h2>
          <div className="mer">
            <span style={{ flex: '1', minWidth: '0' }}>
              {friends && `친구 ${count('FRIEND')}명${count('RECEIVED') ? `, 받은 요청 ${count('RECEIVED')}건` : ''}`}
            </span>
            <Link to="/friends" className="txt" style={{ fontSize: '15px' }}>
              친구 보기
            </Link>
          </div>
        </section>
      </div>
      <button
        type="button"
        className="txt"
        style={{ marginTop: '28px', fontSize: '15px', color: '#6d6860' }}
        onClick={() => setQuitting(true)}
      >
        회원 탈퇴
      </button>
      {quitting && <QuitDialog onClose={() => setQuitting(false)} />}
    </section>
  );
}
