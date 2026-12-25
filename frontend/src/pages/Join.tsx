import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { api, ApiError } from '../api';
import type { Me } from '../api';
import { takeReturnTo, useAuth } from '../auth';

const PROVIDER = { KAKAO: '카카오', GOOGLE: '구글', NAVER: '네이버' };

const AGREEMENTS = [
  { key: 'ageOver14', text: '만 14세 이상이에요' },
  { key: 'terms', text: '이용약관에 동의해요', to: '/terms', label: '이용약관 보기' },
  { key: 'privacy', text: '개인정보 수집과 이용에 동의해요', to: '/privacy', label: '개인정보처리방침 보기' },
] as const;

const NONE = { ageOver14: false, terms: false, privacy: false };

function Check({ on }: { on: boolean }) {
  return (
    <span className="ck" data-on={on}>
      <svg
        width="16"
        height="16"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        <path d="M6 12.500l4 4 8-9" />
      </svg>
    </span>
  );
}

// 가입. 처음 로그인한 사람만 본다
export default function Join() {
  const navigate = useNavigate();
  const { reload, openLogin } = useAuth();
  const [me, setMe] = useState<Me>();
  const [name, setName] = useState('');
  const [agreed, setAgreed] = useState(NONE);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const all = AGREEMENTS.every(({ key }) => agreed[key]);

  useEffect(() => {
    let open = true;
    reload().then(
      (user) => {
        if (!open) return;
        if (user && !user.joined) return setMe(user);
        navigate('/', { replace: true });
        if (!user) openLogin();
      },
      () => open && setError('불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'),
    );
    return () => {
      open = false;
    };
    // 화면을 열 때 한 번만 확인한다
  }, []);

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return setError('이름을 적어 주세요.');
    if (!all) return setError('세 가지 모두 동의해야 시작할 수 있어요.');
    setSaving(true);
    try {
      await api('/api/signup', 'POST', { nickname: name, ...agreed });
      // 이름을 머리말에 보여주려고 다시 읽는다. 실패해도 가입은 끝났으므로 넘어간다
      await reload().catch(() => {});
      navigate(takeReturnTo(), { replace: true });
    } catch (e) {
      setSaving(false);
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 409) navigate('/', { replace: true });
      else if (status === 400) setError('쓸 수 없는 이름이에요. 다른 이름을 적어 주세요.');
      else setError('가입하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
  };

  const alert = error && (
    <p role="alert" style={{ marginBottom: '14px', fontWeight: '600', color: '#ad2a1d' }}>
      {error}
    </p>
  );

  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>가입 | Re:There</title>
      <meta name="robots" content="noindex" />
      {!me ? (
        alert
      ) : (
        <form className="form" style={{ maxWidth: '520px', margin: '0 auto' }} onSubmit={save} noValidate>
          <h1 className="h1">
            반가워요,
            <br />
            어떻게 부를까요?
          </h1>
          <p className="sub" style={{ margin: '10px 0 28px' }}>
            {me.providers[0] && `${PROVIDER[me.providers[0]]} 계정으로 로그인했어요. `}
            이름은 리뷰와 공유한 여행에 보여요.
          </p>
          <div style={{ border: '0', paddingTop: '0' }}>
            <label className="lab" htmlFor="nickname" style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>이름</span>
              <span className="cap">{name.length} / 12</span>
            </label>
            <input
              id="nickname"
              className="fld"
              maxLength={12}
              autoComplete="nickname"
              aria-invalid={!!error && !name.trim()}
              value={name}
              onChange={(e) => {
                setName(e.target.value);
                setError('');
              }}
              placeholder="예: 유수"
            />
          </div>
          <fieldset>
            <legend>약관 동의</legend>
            <button
              type="button"
              className="agr agA"
              role="checkbox"
              aria-checked={all}
              onClick={() => {
                setAgreed({ ageOver14: !all, terms: !all, privacy: !all });
                setError('');
              }}
            >
              <Check on={all} />
              <strong style={{ fontWeight: '700' }}>모두 동의해요</strong>
            </button>
            {AGREEMENTS.map((a) => (
              <div key={a.key} className="agw">
                <button
                  type="button"
                  className="agr"
                  role="checkbox"
                  aria-checked={agreed[a.key]}
                  onClick={() => {
                    setAgreed({ ...agreed, [a.key]: !agreed[a.key] });
                    setError('');
                  }}
                >
                  <Check on={agreed[a.key]} />
                  <span>{a.text}</span>
                </button>
                {'to' in a && (
                  // 적던 이름이 사라지지 않게 새 창으로 연다
                  <Link to={a.to} target="_blank" className="txt" style={{ fontSize: '15px' }} aria-label={a.label}>
                    보기
                  </Link>
                )}
              </div>
            ))}
            {/* 개인정보 동의에 함께 알릴 것 (docs/17 3장) */}
            <p className="cap" style={{ marginTop: '8px' }}>
              로그인한 회사와 회원 번호, 이름(별명)을 본인 확인과 계정 관리에 쓰고, 탈퇴할 때까지 보관해요. 동의하지
              않으면 가입할 수 없지만, 작품과 촬영지는 그대로 볼 수 있어요.
            </p>
          </fieldset>
          {alert}
          <button className="btn pri" type="submit" style={{ width: '100%' }} disabled={saving}>
            시작하기
          </button>
        </form>
      )}
    </section>
  );
}
