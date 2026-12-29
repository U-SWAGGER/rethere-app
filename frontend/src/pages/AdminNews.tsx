import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import type { AdminNews as News } from '../api';
import { useAuth } from '../auth';
import AskDialog from '../components/AskDialog';
import { until } from '../dates';

const EMPTY = { title: '', note: '', path: '' };

// 운영: 새 소식을 써서 받겠다고 한 사람에게 보낸다. 관리자인지는 틀(Admin)에서 본다
export default function AdminNews() {
  const { openLogin } = useAuth();
  const [news, setNews] = useState<News>();
  const [failed, setFailed] = useState(false);
  const [text, setText] = useState(EMPTY);
  const [asking, setAsking] = useState(false);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = () => {
    setFailed(false);
    return api<News>('/api/admin/news').then(setNews, () => setFailed(true));
  };
  useEffect(() => {
    load();
  }, []);

  const ask = (e: FormEvent) => {
    e.preventDefault();
    setMessage('');
    if (!text.title.trim() || !text.note.trim()) return setError('제목과 설명을 적어 주세요.');
    if (!/^\/(?![/\\])\S*$/.test(text.path.trim())) return setError('눌렀을 때 갈 화면을 /works/1처럼 적어 주세요.');
    setError('');
    setAsking(true);
  };

  const send = async () => {
    setAsking(false);
    setSending(true);
    try {
      const { people } = await api<{ people: number }>('/api/admin/news', 'POST', text);
      setText(EMPTY);
      setMessage(`${people}명에게 보냈어요.`);
      await load();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 409) {
        setError('보내지 않았어요. 밤 9시부터 아침 8시 사이이거나, 똑같은 소식을 이미 보냈거나, 받을 사람이 없어요.');
        await load();
      } else if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setError('쓸 수 없는 글자나 주소가 있어요. 다시 적어 주세요.');
      else setError('보냈는지 확인하지 못했어요. 아래 보낸 소식을 다시 불러와 확인해 주세요.');
    } finally {
      setSending(false);
    }
  };

  const field = (key: keyof typeof EMPTY, label: string, max: number, placeholder: string) => (
    <div style={{ marginTop: '18px' }}>
      <label className="lab" htmlFor={`news-${key}`} style={{ display: 'flex', justifyContent: 'space-between' }}>
        <span>{label}</span>
        <span className="cap">
          {text[key].length} / {max}
        </span>
      </label>
      <input
        id={`news-${key}`}
        className="fld"
        maxLength={max}
        autoComplete="off"
        placeholder={placeholder}
        value={text[key]}
        onChange={(e) => {
          setText({ ...text, [key]: e.target.value });
          setError('');
        }}
      />
    </div>
  );

  return (
    <>
      <title>소식 보내기 | Re:There</title>
      {failed && (
        <div className="empty" role="alert">
          <p className="h3">소식을 불러오지 못했어요</p>
          <button type="button" className="btn sec2" onClick={load}>
            다시 불러오기
          </button>
        </div>
      )}
      {!failed && news && (
        <div style={{ maxWidth: '720px', paddingTop: '24px' }}>
          <form className="box adp" onSubmit={ask} noValidate>
            <h2 className="h2" style={{ fontSize: '23px' }}>
              새 소식 쓰기
            </h2>
            <p className="sub" style={{ marginTop: '8px' }}>
              새 소식을 받겠다고 한 {news.agreed}명의 알림함으로 가요. 제목 앞에 (광고)가 붙고, 밤 9시부터 아침 8시까지는
              보낼 수 없어요.
            </p>
            {field('title', '제목', 50, '예: 새 작품이 들어왔어요')}
            {field('note', '설명', 100, '예: 촬영지 세 곳을 지도에서 볼 수 있어요')}
            {field('path', '눌렀을 때 갈 화면', 200, '예: /works/1')}
            {error && (
              <p role="alert" className="bad" style={{ marginTop: '14px' }}>
                {error}
              </p>
            )}
            {message && (
              <p role="status" className="sub" style={{ marginTop: '14px' }}>
                {message}
              </p>
            )}
            <div className="ada">
              <button type="submit" className="btn pri" disabled={sending || !news.agreed}>
                보내기
              </button>
            </div>
          </form>
          <h2 className="h2" style={{ margin: '32px 0 10px', fontSize: '23px' }}>
            보낸 소식
          </h2>
          {news.sent.length === 0 && <p className="sub">아직 보낸 소식이 없어요.</p>}
          {news.sent.map((n) => (
            <Link key={n.id} className="ntr" to={n.path}>
              <span style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
                <strong style={{ display: 'block', fontWeight: '600' }}>{n.title}</strong>
                <span className="sub" style={{ fontSize: '15px' }}>
                  {n.note}
                </span>
              </span>
              <span className="cap" style={{ flex: 'none', textAlign: 'right' }}>
                {until(n.sentAt)}
                <br />
                {n.people}명
              </span>
            </Link>
          ))}
        </div>
      )}
      {asking && news && (
        <AskDialog
          title={`${news.agreed}명에게 보낼까요?`}
          text={`“${text.title.trim()}” 소식이 바로 가요. 보낸 뒤에는 고치거나 거둘 수 없어요.`}
          yes="보내기"
          onYes={send}
          onClose={() => setAsking(false)}
        />
      )}
    </>
  );
}
