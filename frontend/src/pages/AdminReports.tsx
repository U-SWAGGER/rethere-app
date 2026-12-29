import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import type { AdminReport } from '../api';
import { useAuth } from '../auth';
import AskDialog from '../components/AskDialog';
import { ago } from '../dates';
import { PLACE_REASONS, REVIEW_REASONS } from '../report';

const TEXT = {
  reviews: { title: '리뷰 신고', failed: '신고를 불러오지 못했어요' },
  fixes: { title: '고치기 요청', failed: '고치기 요청을 불러오지 못했어요' },
};

const reasonOf = (r: AdminReport) => (r.reviewId === null ? PLACE_REASONS[r.reason] : REVIEW_REASONS[r.reason]);

// 운영: 리뷰 신고와 정보 고치기 요청. 두 탭이 함께 쓴다. 관리자인지는 틀(Admin)에서 본다
export default function AdminReports({ kind }: { kind: keyof typeof TEXT }) {
  const [reports, setReports] = useState<AdminReport[]>();
  const [failed, setFailed] = useState(false);
  const [picked, setPicked] = useState<number>();
  const [message, setMessage] = useState<string>();

  const load = () => {
    setFailed(false);
    return api<AdminReport[]>('/api/admin/reports').then(
      (all) => setReports(all.filter((r) => (r.reviewId === null) === (kind === 'fixes'))),
      () => setFailed(true),
    );
  };
  useEffect(() => {
    load();
  }, []);

  const report = reports?.find((r) => r.id === picked) ?? reports?.[0];

  // 리뷰를 지우면 같은 리뷰의 다른 신고도 끝나므로 다시 읽는다
  const done = (text: string) => {
    setMessage(text);
    load();
  };

  return (
    <>
      <title>{`${TEXT[kind].title} | Re:There`}</title>
      {message && (
        <p role="status" className="sub" style={{ marginTop: '18px' }}>
          {message}
        </p>
      )}
      {failed && (
        <div className="empty" role="alert">
          <p className="h3">{TEXT[kind].failed}</p>
          <button type="button" className="btn sec2" onClick={load}>
            다시 불러오기
          </button>
        </div>
      )}
      {!failed && reports?.length === 0 && (
        <div className="empty">
          <p className="h3">모두 확인했어요</p>
          <p className="sub">새로 들어오면 여기에 모여요.</p>
        </div>
      )}
      {!failed && report && (
        <div className="adg">
          <div className="box pks" role="group" aria-label={`${TEXT[kind].title} ${reports?.length}개`}>
            {reports?.map((r) => (
              <button key={r.id} type="button" className="pk" aria-pressed={r === report} onClick={() => setPicked(r.id)}>
                <span style={{ flex: '1', minWidth: '0' }}>
                  <strong style={{ display: 'block', fontWeight: '600' }}>{r.placeName}</strong>
                  <span className="cap">{reasonOf(r)}</span>
                </span>
                <span className="cap" style={{ flex: 'none' }}>
                  {ago(r.createdAt)}
                </span>
              </button>
            ))}
          </div>
          <ReportForm key={report.id} report={report} onDone={done} />
        </div>
      )}
    </>
  );
}

function ReportForm({ report, onDone }: { report: AdminReport; onDone: (message: string) => void }) {
  const { openLogin } = useAuth();
  const [notVisited, setNotVisited] = useState(report.reason === 'NOT_VISITED');
  const [asking, setAsking] = useState(false);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(false);

  const resolve = async (accept: boolean) => {
    const forReview = report.reviewId !== null;
    setAsking(false);
    setSending(true);
    setError(false);
    try {
      await api(`/api/admin/reports/${report.id}/resolve`, 'POST', { accept, ...(accept && forReview && { notVisited }) });
      onDone(`${report.placeName}: ${!accept ? '그대로 뒀어요.' : forReview ? '리뷰를 지웠어요.' : '처리했어요.'}`);
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 409 || status === 404) return onDone('그사이 처리했거나 지워진 것이에요. 목록을 다시 불러왔어요.');
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setError(true);
      setSending(false);
    }
  };

  return (
    <div className="box adp">
      <h2 className="h2" style={{ fontSize: '23px' }}>
        {report.placeName}
      </h2>
      <dl className="dl" style={{ marginTop: '18px', borderTop: '1px solid var(--line)' }}>
        <dt>{report.reviewId === null ? '다른 점' : '신고한 이유'}</dt>
        <dd>{reasonOf(report)}</dd>
        {report.reviewId === null ? (
          <>
            <dt>적은 글</dt>
            <dd style={{ whiteSpace: 'pre-line', overflowWrap: 'anywhere' }}>{report.note ?? '없음'}</dd>
          </>
        ) : (
          <>
            <dt>쓴 사람</dt>
            <dd>{report.nickname}</dd>
            <dt>방문한 날</dt>
            <dd>
              {report.visitedOn.replaceAll('-', '.')} · 5점 중 {report.rating}점
            </dd>
            <dt>리뷰의 글</dt>
            <dd style={{ whiteSpace: 'pre-line', overflowWrap: 'anywhere' }}>{report.content ?? '없음'}</dd>
          </>
        )}
      </dl>
      {report.reviewId === null ? (
        <p className="cap" style={{ marginTop: '14px' }}>
          여기서는 장소가 바뀌지 않아요. ‘장소 자료’에서 고친 뒤에 ‘처리했어요’를 눌러 주세요.
        </p>
      ) : (
        <>
          <label style={{ marginTop: '14px', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <input type="checkbox" checked={notVisited} onChange={(e) => setNotVisited(e.target.checked)} />
            가지 않고 쓴 리뷰예요
          </label>
          <p className="cap" style={{ marginTop: '6px' }}>
            표시하고 지우면 현장 상태로 답한 것도 빼고, 장소의 마지막 확인일을 다시 계산해요.
          </p>
        </>
      )}
      {error && (
        <p role="alert" className="bad" style={{ marginTop: '14px' }}>
          처리하지 못했어요. 잠시 뒤에 다시 눌러 주세요.
        </p>
      )}
      <div className="ada">
        {report.reviewId === null ? (
          <button type="button" className="btn pri" disabled={sending} onClick={() => resolve(true)}>
            처리했어요
          </button>
        ) : (
          <button type="button" className="btn pri" disabled={sending} onClick={() => setAsking(true)}>
            리뷰 지우기
          </button>
        )}
        <button type="button" className="btn sec2" disabled={sending} onClick={() => resolve(false)}>
          그대로 두기
        </button>
        {report.reviewId === null && (
          <Link to={`/admin/places?place=${report.placeId}`} className="txt">
            장소 자료 고치기
          </Link>
        )}
        {report.reviewId !== null && (
          <Link to={`/admin/users?q=${report.userId}`} className="txt">
            쓴 사람의 계정
          </Link>
        )}
        {report.open && (
          <Link to={`/places/${report.placeId}`} className="txt">
            장소 보기
          </Link>
        )}
      </div>
      {asking && (
        <AskDialog
          title="이 리뷰를 지울까요?"
          text={`바로 보이지 않게 되고 되살릴 수 없어요. 쓴 사람에게는 알리지 않아요.${notVisited ? ' 현장 상태로 답한 것도 함께 빠져요.' : ''}`}
          yes="지우기"
          onYes={() => resolve(true)}
          onClose={() => setAsking(false)}
        />
      )}
    </div>
  );
}
