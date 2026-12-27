import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api, ApiError } from '../api';
import mapPin from '../assets/map-pin.webp';
import { rememberPage, useAuth } from '../auth';
import { until } from '../dates';

type InviteInfo = { title: string; inviterName: string; expiresAt: string };

// 일행 초대 수락. 수락하기 전에는 여행 제목과 초대한 사람만 보인다
export default function Invite() {
  const { key } = useParams();
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  const path = `/api/invites/${encodeURIComponent(key!)}`;
  const [invite, setInvite] = useState<InviteInfo>();
  const [ended, setEnded] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let open = true;
    setInvite(undefined);
    setEnded(false);
    setError('');
    api<InviteInfo>(path).then(
      (i) => open && setInvite(i),
      (e) => {
        if (!open) return;
        if (e instanceof ApiError && e.status === 404) setEnded(true);
        else setError('불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.');
      },
    );
    return () => {
      open = false;
    };
  }, [path]);

  const accept = async () => {
    if (!me) return openLogin();
    if (!me.joined) {
      // 가입을 끝내면 이 초대로 돌아온다
      rememberPage();
      return navigate('/join');
    }
    setBusy(true);
    setError('');
    try {
      const { tripId } = await api<{ tripId: number }>(`${path}/accept`, 'POST');
      navigate(`/trips/${tripId}`, { replace: true });
    } catch (e) {
      setBusy(false);
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 404) setEnded(true);
      else setError('수락하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
  };

  return (
    <section className="wrap" style={{ paddingTop: '104px', paddingBottom: '40px', textAlign: 'center' }}>
      <title>일행 초대 | Re:There</title>
      <meta name="robots" content="noindex" />
      {ended ? (
        <>
          <h1 className="h1">쓸 수 없는 초대예요</h1>
          <p className="sub" style={{ margin: '10px 0 28px' }}>
            기간이 끝났거나 링크가 바뀌었어요. 보낸 사람에게 새 링크를 받아 주세요.
          </p>
          <Link to="/" className="btn sec2">
            첫 화면으로
          </Link>
        </>
      ) : (
        invite && (
          <>
            <img src={mapPin} alt="" width="200" height="140" style={{ margin: '0 auto 18px', objectFit: 'contain' }} />
            <p className="sub" style={{ fontSize: '18px' }}>
              {invite.inviterName} 님이 함께 가자고 해요
            </p>
            <h1 className="h1" style={{ margin: '6px 0 10px', overflowWrap: 'anywhere' }}>
              {invite.title}
            </h1>
            <p className="sub" style={{ maxWidth: '420px', margin: '0 auto 28px' }}>
              수락하면 일정을 함께 수정하고 정산과 메모를 같이 쓸 수 있어요.
            </p>
            <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'center', gap: '8px' }}>
              <button type="button" className="btn pri" style={{ minWidth: '160px' }} disabled={busy} onClick={accept}>
                수락하기
              </button>
              <Link to="/" className="btn sec2">
                다음에 할게요
              </Link>
            </div>
            <p className="cap" style={{ marginTop: '18px' }}>
              이 초대는 {until(invite.expiresAt)}까지 쓸 수 있어요.
            </p>
          </>
        )
      )}
      {error && (
        <p role="alert" className="bad" style={{ marginTop: '18px' }}>
          {error}
        </p>
      )}
    </section>
  );
}
