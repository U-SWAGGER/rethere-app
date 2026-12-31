import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import type { OpenRequest } from '../api';
import { useAuth } from '../auth';
import { sameWork } from '../placeRequest';

const EMPTY = { workTitle: '', episode: '', scene: '', link: '' };
const DRAFT = 'requestDraft';
const STEPS = [
  ['요청을 모아요', '같은 장면을 찾는 요청은 하나로 합쳐요.'],
  ['후보를 찾아요', '기사와 공공자료에서 장소를 찾아요.'],
  ['사람이 확인해요', '근거가 있는지 운영자가 살펴봐요.'],
  ['지도에 올려요', '등록되면 요청한 분께 알려 드려요.'],
];

// 촬영지 찾기 요청. 중간발표까지는 이 화면으로 오는 단추를 숨긴다 [결정, 2026-12-28]
export default function Request() {
  const { me, openLogin } = useAuth();
  const [form, setForm] = useState<typeof EMPTY>(() => JSON.parse(sessionStorage.getItem(DRAFT) ?? 'null') ?? EMPTY);
  const [open, setOpen] = useState<OpenRequest[]>([]);
  const [sent, setSent] = useState<string>();
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string>();
  const joined = me?.joined;

  // 찾는 중인 요청을 못 읽어도 요청은 보낼 수 있다
  useEffect(() => {
    if (joined) api<OpenRequest[]>('/api/requests').then(setOpen, () => {});
  }, [joined]);

  const set = (key: keyof typeof EMPTY) => (e: { target: { value: string } }) => {
    setForm({ ...form, [key]: e.target.value });
    setError(undefined);
  };

  const send = async (url: string, body?: object) => {
    if (!joined) {
      // 로그인하고 돌아오면 이어서 쓴다
      sessionStorage.setItem(DRAFT, JSON.stringify(form));
      return openLogin();
    }
    setSending(true);
    setError(undefined);
    try {
      await api(url, 'POST', body);
      sessionStorage.removeItem(DRAFT);
      return true;
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        sessionStorage.setItem(DRAFT, JSON.stringify(form));
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else if (status === 429) setError('하루에 보낼 수 있는 만큼 보냈어요. 내일 다시 보내 주세요.');
      else if (status === 404) setError('그사이 찾기가 끝난 요청이에요.');
      else if (status === 400) setError('쓸 수 없는 글자나 주소가 있어요. 링크는 https://로 시작해야 해요.');
      else setError('보내지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    } finally {
      setSending(false);
    }
  };

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (!form.workTitle.trim() || !form.scene.trim()) return setError('작품 이름과 기억나는 장면을 적어 주세요.');
    // 서버는 한 줄만 받는다
    if (await send('/api/requests', { ...form, scene: form.scene.replace(/\s+/g, ' ') })) setSent(form.workTitle.trim());
  };

  const wait = async (r: OpenRequest) => {
    if (await send(`/api/requests/${r.id}/wait`))
      setOpen(open.map((o) => (o.id === r.id ? { ...o, mine: true, waiting: o.waiting + 1 } : o)));
  };

  const same = open.filter((r) => sameWork(r.workTitle, form.workTitle));

  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>촬영지 찾기 요청 | Re:There</title>
      {sent ? (
        <div style={{ maxWidth: '560px', padding: '40px 0' }}>
          <h1 className="h1">요청을 받았어요</h1>
          <p role="status" style={{ margin: '12px 0 24px', fontSize: '18px', overflowWrap: 'anywhere' }}>
            ‘{sent}’의 장소를 찾으면 알려 드릴게요. 진행 상태는 내 정보에서 볼 수 있어요.
          </p>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
            <Link to="/works" className="btn pri">
              작품 둘러보기
            </Link>
            <button
              type="button"
              className="btn sec2"
              onClick={() => {
                setForm(EMPTY);
                setSent(undefined);
              }}
            >
              하나 더 요청하기
            </button>
          </div>
        </div>
      ) : (
        <div className="split">
          <form className="form" onSubmit={submit} noValidate>
            <h1 className="h1">
              어떤 장면의 장소를
              <br />
              찾아 드릴까요?
            </h1>
            <p className="sub" style={{ margin: '10px 0 28px' }}>
              2023년 이후 작품도 요청하면 찾아서 등록해요.
            </p>
            <div style={{ display: 'grid', gap: '20px' }}>
              <div>
                <label className="lab" htmlFor="q1">
                  작품 이름
                </label>
                <input
                  id="q1"
                  className="fld"
                  maxLength={100}
                  value={form.workTitle}
                  onChange={set('workTitle')}
                  placeholder="예: 폭싹 속았수다"
                />
              </div>
              {same.length > 0 && (
                <section aria-label="이미 찾고 있는 장면">
                  <h2 className="lab">이미 찾고 있는 장면이에요</h2>
                  {same.map((r) => (
                    <div key={r.id} className="mer">
                      <span style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
                        {r.scene}
                        <span className="cap" style={{ display: 'block' }}>
                          {[r.workTitle, r.episode, `${r.waiting}명이 기다려요`].filter(Boolean).join(' · ')}
                        </span>
                      </span>
                      <button
                        type="button"
                        className="btn sec2"
                        disabled={r.mine || sending}
                        aria-label={`${r.scene}, ${r.mine ? '기다리는 중' : '저도 기다려요'}`}
                        onClick={() => wait(r)}
                      >
                        {r.mine ? '기다리는 중' : '저도 기다려요'}
                      </button>
                    </div>
                  ))}
                </section>
              )}
              <div>
                <label className="lab" htmlFor="q2">
                  회차 <span className="cap">몰라도 돼요</span>
                </label>
                <input
                  id="q2"
                  className="fld"
                  maxLength={20}
                  value={form.episode}
                  onChange={set('episode')}
                  placeholder="예: 3화"
                />
              </div>
              <div>
                <label className="lab" htmlFor="q3" style={{ display: 'flex', justifyContent: 'space-between' }}>
                  <span>기억나는 장면</span>
                  <span className="cap">{form.scene.length} / 100</span>
                </label>
                <textarea
                  id="q3"
                  className="fld"
                  maxLength={100}
                  style={{ height: '120px', padding: '12px 14px', resize: 'vertical', display: 'block' }}
                  value={form.scene}
                  onChange={set('scene')}
                  placeholder="예: 유채꽃밭 옆 돌담길을 나란히 걷던 장면"
                />
              </div>
              <div>
                <label className="lab" htmlFor="q4">
                  참고 링크 <span className="cap">없어도 돼요</span>
                </label>
                <input
                  id="q4"
                  className="fld"
                  type="url"
                  maxLength={500}
                  value={form.link}
                  onChange={set('link')}
                  placeholder="https://"
                />
              </div>
              {error && (
                <p role="alert" className="bad">
                  {error}
                </p>
              )}
              <button className="btn pri" type="submit" disabled={sending}>
                요청 보내기
              </button>
              <p className="cap">
                작품 장면을 캡처한 사진은 받지 않아요. 누군가 살고 있는 집을 묻는 요청은 등록하지 않아요. 적은 장면은
                운영자가 확인한 뒤 다른 회원에게도 보여요.
              </p>
            </div>
          </form>
          <aside className="stick">
            <h2 className="h3">이렇게 찾아요</h2>
            <ol style={{ marginTop: '10px' }}>
              {STEPS.map(([title, text], i) => (
                <li key={title} className="lrow" style={{ minHeight: '76px', alignItems: 'flex-start', padding: '14px 0' }}>
                  <span style={{ width: '24px', flex: 'none', fontWeight: '700', color: '#cf3425' }}>{i + 1}</span>
                  <span>
                    <strong style={{ display: 'block', fontWeight: '700' }}>{title}</strong>
                    <span className="sub" style={{ fontSize: '15px' }}>
                      {text}
                    </span>
                  </span>
                </li>
              ))}
            </ol>
          </aside>
        </div>
      )}
    </section>
  );
}
