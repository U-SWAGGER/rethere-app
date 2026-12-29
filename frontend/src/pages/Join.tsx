import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { api, ApiError, PROVIDER } from '../api';
import type { Me } from '../api';
import { takeReturnTo, useAuth } from '../auth';
import Check from '../components/Check';
import LegalDialog from '../components/LegalDialog';
import { useMapConsent } from '../mapConsent';
import { PrivacyText } from './Privacy';
import { TermsText } from './Terms';

// 지도에 전달되는 정보. 지도 자리에서 물을 때와 같은 내용이다 (MapBox)
function MapText() {
  return (
    <section>
      <p>
        지도를 열면 IP 주소, 브라우저 정보, 지도에서 본 위치가{' '}
        <strong>네이버 클라우드 주식회사와 네이버 주식회사에 전달됩니다.</strong> 두 회사는 지도를 운영하고 품질을 높이는 데
        씁니다. 얼마나 보관하는지는 네이버의 지도 약관에 적혀 있지 않습니다.
      </p>
      <p>
        동의하지 않아도 가입할 수 있고 장소 정보는 모두 볼 수 있습니다. 나중에 지도를 열 때 동의하거나, 지도에 있는 “지도
        동의 취소”로 언제든 거둘 수 있습니다.
      </p>
    </section>
  );
}

// 개인정보에는 받는 정보, 쓰는 곳, 보관 기간을 그 자리에서 함께 알린다 (docs/17 5장)
const AGREEMENTS = [
  { key: 'ageOver14', required: true, text: '만 14세 이상이에요' },
  { key: 'terms', required: true, text: '이용약관 동의', title: '이용약관', Text: TermsText },
  {
    key: 'privacy',
    required: true,
    text: '개인정보 수집과 이용 동의',
    title: '개인정보 처리방침',
    Text: PrivacyText,
    note: (
      <>
        로그인한 회사와 회원 번호, 이름(별명)을 본인 확인과 계정 관리에 쓰고, <strong>탈퇴할 때까지 보관</strong>해요.
      </>
    ),
  },
  {
    key: 'map',
    required: false,
    text: '네이버 지도 이용 동의',
    title: '네이버 지도 이용 동의',
    Text: MapText,
    note: '지도를 볼 때 이용 정보가 네이버에 전달돼요. 동의하지 않아도 가입할 수 있어요.',
  },
  {
    key: 'news',
    required: false,
    text: '새 소식 받기 (광고)',
    note: '새 작품이나 이벤트 소식을 알림함으로 보내 드려요. 동의한 때는 끄거나 탈퇴할 때까지 보관하고, 내 정보에서 언제든 끌 수 있어요. 동의하지 않아도 가입할 수 있어요.',
  },
  {
    key: 'usage',
    required: false,
    text: '이용 기록 분석',
    note: '어느 화면을 몇 번 열었는지 수만 세서 서비스를 고치는 데 써요. 누가 봤는지는 남기지 않고 90일 뒤에 지워요. 동의한 때는 끄거나 탈퇴할 때까지 보관하고, 내 정보에서 언제든 끌 수 있어요. 동의하지 않아도 가입할 수 있어요.',
  },
] as const;

const agreeAll = (on: boolean) => ({ ageOver14: on, terms: on, privacy: on, map: on, news: on, usage: on });

// 가입. 처음 로그인한 사람만 본다. 약관에 동의한 다음 이름을 적는다
export default function Join() {
  const navigate = useNavigate();
  const { reload, openLogin } = useAuth();
  const [me, setMe] = useState<Me>();
  const [name, setName] = useState('');
  const [agreed, setAgreed] = useState(agreeAll(false));
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [reading, setReading] = useState<string>();
  const [naming, setNaming] = useState(false);
  const { choose } = useMapConsent();
  const all = AGREEMENTS.every(({ key }) => agreed[key]);
  const ready = AGREEMENTS.every(({ key, required }) => agreed[key] || !required);
  const legal = AGREEMENTS.find((a) => a.key === reading);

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
    setSaving(true);
    try {
      const { map, news, usage, ...required } = agreed;
      await api('/api/signup', 'POST', { nickname: name, ...required });
      if (map) {
        choose('yes');
        // 계정에 남기지 못해도 가입은 끝났다. 다른 기기에서는 지도를 열 때 다시 묻는다
        await api('/api/me/map-consent', 'PUT').catch(() => {});
      }
      // 남기지 못하면 소식이 가지 않을 뿐이다. 내 정보에서 다시 켤 수 있다
      if (news) await api('/api/me/notification-settings', 'PATCH', { news }).catch(() => {});
      if (usage) await api('/api/me/usage-consent', 'PUT').catch(() => {});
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
        <form
          className="form"
          style={{ maxWidth: '520px', margin: '0 auto' }}
          onSubmit={(e) => {
            if (naming) return save(e);
            e.preventDefault();
            if (ready) setNaming(true);
          }}
          noValidate
        >
          {!naming ? (
            <>
              <h1 className="h1">
                환영해요!
                <br />
                약관에 동의해 주세요
              </h1>
              <p className="sub" style={{ margin: '10px 0 28px' }}>
                {me.providers[0] && `${PROVIDER[me.providers[0]]} 계정으로 로그인했어요. `}
                가입하려면 필수 항목에 동의해 주세요.
              </p>
              <div className="ags">
                <button
                  type="button"
                  className="agr agA"
                  role="checkbox"
                  aria-checked={all}
                  onClick={() => setAgreed(agreeAll(!all))}
                >
                  <Check on={all} />
                  <span>
                    <strong>전체 동의</strong> <span className="cap">선택 항목도 함께 동의해요</span>
                  </span>
                </button>
                {AGREEMENTS.map((a) => (
                  <div key={a.key}>
                    <div className="agw">
                      <button
                        type="button"
                        className="agr"
                        role="checkbox"
                        aria-checked={agreed[a.key]}
                        aria-describedby={'note' in a ? `note-${a.key}` : undefined}
                        onClick={() => setAgreed({ ...agreed, [a.key]: !agreed[a.key] })}
                      >
                        <Check on={agreed[a.key]} />
                        <span>
                          <b className={a.required ? 'must' : undefined}>{a.required ? '필수' : '선택'}</b> {a.text}
                        </span>
                      </button>
                      {'Text' in a && (
                        <button
                          type="button"
                          className="ib"
                          aria-label={`${a.title} 보기`}
                          onClick={() => setReading(a.key)}
                        >
                          <svg
                            width="20"
                            height="20"
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="1.8"
                            strokeLinecap="round"
                            strokeLinejoin="round"
                            aria-hidden="true"
                          >
                            <path d="m9 5 7 7-7 7" />
                          </svg>
                        </button>
                      )}
                    </div>
                    {'note' in a && (
                      <p id={`note-${a.key}`} className="agn">
                        {a.note}
                      </p>
                    )}
                  </div>
                ))}
              </div>
              <p className="sub" style={{ margin: '18px 0', fontSize: '15px' }}>
                동의하지 않을 수 있어요. 필수 항목에 동의하지 않으면 가입할 수 없지만, 작품과 촬영지는 그대로 볼 수 있어요.
              </p>
              <button className="btn pri" type="submit" style={{ width: '100%' }} disabled={!ready}>
                동의하고 계속하기
              </button>
            </>
          ) : (
            <>
              <h1 className="h1">
                반가워요,
                <br />
                어떻게 부를까요?
              </h1>
              <p className="sub" style={{ margin: '10px 0 28px' }}>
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
                  autoFocus
                  aria-invalid={!!error && !name.trim()}
                  value={name}
                  onChange={(e) => {
                    setName(e.target.value);
                    setError('');
                  }}
                  placeholder="예: 유수"
                />
              </div>
              {alert}
              <button className="btn pri" type="submit" style={{ width: '100%' }} disabled={saving}>
                시작하기
              </button>
              <button
                type="button"
                className="btn sec2"
                style={{ width: '100%', marginTop: '8px' }}
                disabled={saving}
                onClick={() => {
                  setNaming(false);
                  setError('');
                }}
              >
                이전
              </button>
            </>
          )}
        </form>
      )}
      {legal && 'Text' in legal && (
        <LegalDialog title={legal.title} onClose={() => setReading(undefined)}>
          <legal.Text />
        </LegalDialog>
      )}
    </section>
  );
}
