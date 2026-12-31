import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api, ApiError } from '../api';
import mapPin from '../assets/map-pin.webp';
import { useAuth, useMember } from '../auth';
import { until } from '../dates';

type InviteInfo = { title: string; inviterName: string; expiresAt: string | null };

// 전에 보낸 초대 링크. 링크로 들어오는 것은 없앴고(#224) 안내만 한다
export default function Invite() {
  return (
    <section className="wrap" style={{ paddingTop: '104px', paddingBottom: '40px', textAlign: 'center' }}>
      <title>일행 초대 | Re:There</title>
      <meta name="robots" content="noindex" />
      <h1 className="h1">쓸 수 없는 초대예요</h1>
      <p className="sub" style={{ margin: '10px 0 28px' }}>
        이제 링크로는 초대하지 않아요. 보낸 사람에게 내 친구 코드를 알려 주고 다시 초대해 달라고 해 주세요.
      </p>
      <Link to="/friends" className="btn sec2">
        내 친구 코드 보기
      </Link>
    </section>
  );
}

// 초대를 받은 사람. 그 사람만 볼 수 있어서 로그인해야 한다
export function FriendInvite() {
  const { tripId } = useParams();
  if (!useMember()) return null;
  return (
    <Accept
      path={`/api/trips/${encodeURIComponent(tripId!)}/invites/me`}
      ended="기간이 끝났거나 초대가 취소됐어요. 함께 가려면 다시 초대해 달라고 해 주세요."
    />
  );
}

// 일행 초대 수락. 수락하기 전에는 여행 제목과 초대한 사람만 보인다
function Accept({ path, ended: endedText }: { path: string; ended: string }) {
  const { openLogin } = useAuth();
  const navigate = useNavigate();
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
        const status = e instanceof ApiError ? e.status : 0;
        if (status === 404) setEnded(true);
        else if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
        else setError('불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.');
      },
    );
    return () => {
      open = false;
    };
  }, [path, openLogin]);

  const accept = async () => {
    setBusy(true);
    setError('');
    try {
      const { tripId } = await api<{ tripId: number }>(`${path}/accept`, 'POST');
      // 여행 화면이 이름만 적어 둔 사람 가운데 본인이 있는지 묻는다
      navigate(`/trips/${tripId}`, { replace: true, state: { joined: true } });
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
            {endedText}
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
            {invite.expiresAt && (
              <p className="cap" style={{ marginTop: '18px' }}>
                이 초대는 {until(invite.expiresAt)}까지 쓸 수 있어요.
              </p>
            )}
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
