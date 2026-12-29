import { useEffect, useState } from 'react';
import { api, ApiError } from '../api';
import type { AdminRequest } from '../api';
import { useAuth } from '../auth';
import { ago } from '../dates';

type Place = { id: number; name: string; hidden: boolean; locationVisibility: string; notice: string | null };

// 운영: 촬영지 찾기 요청. 기다리는 사람이 많은 것부터 나온다. 관리자인지는 틀(Admin)에서 본다
export default function AdminRequests() {
  const [list, setList] = useState<AdminRequest[]>();
  const [places, setPlaces] = useState<Place[]>([]);
  const [failed, setFailed] = useState(false);
  const [picked, setPicked] = useState<number>();
  const [message, setMessage] = useState<string>();

  const load = () => {
    setFailed(false);
    return Promise.all([api<AdminRequest[]>('/api/admin/requests'), api<Place[]>('/api/admin/places')]).then(
      ([requests, all]) => {
        setList(requests);
        // 위치를 숨겼는데 안내가 없으면 화면에 나오지 않는다
        setPlaces(all.filter((p) => !p.hidden && (p.locationVisibility === 'EXACT' || p.notice)));
      },
      () => setFailed(true),
    );
  };
  useEffect(() => {
    load();
  }, []);

  const request = list?.find((r) => r.id === picked) ?? list?.[0];

  return (
    <>
      <title>찾기 요청 | Re:There</title>
      {message && (
        <p role="status" className="sub" style={{ marginTop: '18px' }}>
          {message}
        </p>
      )}
      {failed && (
        <div className="empty" role="alert">
          <p className="h3">찾기 요청을 불러오지 못했어요</p>
          <button type="button" className="btn sec2" onClick={load}>
            다시 불러오기
          </button>
        </div>
      )}
      {!failed && list?.length === 0 && (
        <div className="empty">
          <p className="h3">모두 확인했어요</p>
          <p className="sub">새로 들어오면 여기에 모여요.</p>
        </div>
      )}
      {!failed && list && request && (
        <div className="adg">
          <div className="box pks" role="group" aria-label={`찾기 요청 ${list.length}개`}>
            {list.map((r) => (
              <button key={r.id} type="button" className="pk" aria-pressed={r === request} onClick={() => setPicked(r.id)}>
                <span style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
                  <strong style={{ display: 'block', fontWeight: '600' }}>{r.workTitle}</strong>
                  <span className="cap">
                    {r.status === 'SEARCHING' ? '찾는 중' : '요청 받음'} · {r.waiting}명
                  </span>
                </span>
                <span className="cap" style={{ flex: 'none' }}>
                  {ago(r.createdAt)}
                </span>
              </button>
            ))}
          </div>
          <RequestForm
            key={request.id}
            request={request}
            others={list.filter((r) => r !== request)}
            places={places}
            onDone={(text) => {
              setPicked(request.id);
              setMessage(text);
              load();
            }}
          />
        </div>
      )}
    </>
  );
}

type FormProps = { request: AdminRequest; others: AdminRequest[]; places: Place[]; onDone: (message: string) => void };

function RequestForm({ request, others, places, onDone }: FormProps) {
  const { openLogin } = useAuth();
  const [placeId, setPlaceId] = useState('');
  const [reason, setReason] = useState('');
  const [into, setInto] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(false);

  const act = async (action: string, text: string, body?: object) => {
    setSending(true);
    setError(false);
    try {
      await api(`/api/admin/requests/${request.id}/${action}`, 'POST', body);
      onDone(`${request.workTitle}: ${text}`);
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 409 || status === 404) onDone('그사이 처리한 요청이에요. 목록을 다시 불러왔어요.');
      else if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setError(true);
    } finally {
      setSending(false);
    }
  };

  const row = { marginTop: '14px', display: 'flex', flexWrap: 'wrap', gap: '8px' } as const;
  const grow = { flex: '1 1 200px', minWidth: '0' } as const;
  return (
    <div className="box adp">
      <h2 className="h2" style={{ fontSize: '23px', overflowWrap: 'anywhere' }}>
        {request.workTitle}
      </h2>
      <dl className="dl" style={{ marginTop: '18px', borderTop: '1px solid var(--line)' }}>
        <dt>회차</dt>
        <dd>{request.episode ?? '모름'}</dd>
        <dt>장면</dt>
        <dd style={{ overflowWrap: 'anywhere' }}>{request.scene}</dd>
        <dt>참고 링크</dt>
        <dd style={{ overflowWrap: 'anywhere' }}>
          {request.link ? (
            <a href={request.link} target="_blank" rel="noopener noreferrer nofollow">
              {request.link}
            </a>
          ) : (
            '없음'
          )}
        </dd>
        <dt>기다리는 사람</dt>
        <dd>{request.waiting}명</dd>
      </dl>
      {request.status === 'WAITING' && (
        <>
          <p className="cap" style={{ marginTop: '14px' }}>
            찾기 시작하면 작품과 장면이 다른 회원에게도 보여요. 사는 집, 공개하지 않는 위치, 개인정보가 적혀 있으면
            시작하지 말고 닫아 주세요.
          </p>
          <div style={row}>
            <button type="button" className="btn pri" disabled={sending} onClick={() => act('search', '찾기 시작했어요.')}>
              찾기 시작
            </button>
          </div>
        </>
      )}
      <div style={row}>
        <select className="sel" style={grow} aria-label="올린 장소" value={placeId} onChange={(e) => setPlaceId(e.target.value)}>
          <option value="">올린 장소 고르기</option>
          {places.map((p) => (
            <option key={p.id} value={p.id}>
              {p.name}
            </option>
          ))}
        </select>
        <button
          type="button"
          className="btn sec2"
          disabled={sending || !placeId}
          onClick={() => act('done', '지도에 올렸다고 알렸어요.', { placeId: Number(placeId) })}
        >
          올렸다고 알리기
        </button>
      </div>
      <div style={row}>
        <select className="sel" style={grow} aria-label="닫는 까닭" value={reason} onChange={(e) => setReason(e.target.value)}>
          <option value="">닫는 까닭 고르기</option>
          <option value="NOT_FOUND">장소를 찾지 못함</option>
          <option value="HOME">누군가 사는 집</option>
        </select>
        <button
          type="button"
          className="btn sec2"
          disabled={sending || !reason}
          onClick={() => act('close', '닫고 알렸어요.', { reason })}
        >
          닫기
        </button>
      </div>
      {others.length > 0 && (
        <div style={row}>
          <select className="sel" style={grow} aria-label="합칠 요청" value={into} onChange={(e) => setInto(e.target.value)}>
            <option value="">같은 요청 고르기</option>
            {others.map((r) => (
              <option key={r.id} value={r.id}>
                {r.workTitle}: {r.scene}
              </option>
            ))}
          </select>
          <button
            type="button"
            className="btn sec2"
            disabled={sending || !into}
            onClick={() => act('merge', '고른 요청으로 합쳤어요.', { into: Number(into) })}
          >
            이 요청을 합치기
          </button>
        </div>
      )}
      {error && (
        <p role="alert" className="bad" style={{ marginTop: '14px' }}>
          처리하지 못했어요. 잠시 뒤에 다시 눌러 주세요.
        </p>
      )}
    </div>
  );
}
