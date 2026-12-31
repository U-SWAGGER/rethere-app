import { useEffect, useState } from 'react';
import { api, ApiError } from '../api';
import type { AdminPlace, PlaceChange } from '../api';
import { useAuth } from '../auth';
import { LEVELS, STATES } from '../placeLabels';
import AskDialog from './AskDialog';

const FIELDS: Record<PlaceChange['field'], string> = {
  NAME: '장소 이름',
  ADDRESS: '주소',
  STATE: '지금 상태',
  LOCATION: '위치 공개',
  NOTICE: '안내',
  CHECK: '확인 아이콘',
};

function show(field: PlaceChange['field'], value: string | null) {
  if (value === null) return '없음';
  if (field === 'STATE') return STATES[value as AdminPlace['state']] ?? value;
  if (field === 'CHECK') return { 자동: '공식', 관리자: '비공식', 없음: '미분류' }[value] ?? value;
  if (field === 'LOCATION') return LEVELS[value as AdminPlace['locationVisibility']] ?? value;
  return value;
}

const when = new Intl.DateTimeFormat('ko-KR', { dateStyle: 'short', timeStyle: 'short' });

// 운영: 바뀐 기록과 되돌리기. place가 바뀌면(다른 장소를 고르거나 저장하면) 다시 읽는다
export default function PlaceChanges({ place, onUndone }: { place: AdminPlace; onUndone: () => void }) {
  const { openLogin } = useAuth();
  const [changes, setChanges] = useState<PlaceChange[]>();
  const [failed, setFailed] = useState(false);
  const [tries, setTries] = useState(0);
  const [asking, setAsking] = useState<PlaceChange>();
  const [sending, setSending] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();

  useEffect(() => {
    let old = false;
    setFailed(false);
    api<PlaceChange[]>(`/api/admin/changes?placeId=${place.id}`).then(
      (found) => !old && setChanges(found),
      () => !old && setFailed(true),
    );
    return () => {
      old = true;
    };
  }, [place, tries]);

  const undo = async (change: PlaceChange, force = false) => {
    setAsking(undefined);
    setSending(true);
    setMessage(undefined);
    try {
      await api(`/api/admin/changes/${change.id}/undo${force ? '?force=true' : ''}`, 'POST');
      setMessage({ text: '되돌렸어요.' });
      onUndone();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 409) setAsking(change);
      else if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setMessage({ text: '되돌리지 못했어요. 새로고침한 뒤에 다시 눌러 주세요.', error: true });
    } finally {
      setSending(false);
    }
  };

  return (
    <section className="adl" aria-labelledby="changes-title">
      <h3 className="h3" id="changes-title">
        바뀐 기록
      </h3>
      {message && (
        <p role={message.error ? 'alert' : 'status'} className={message.error ? 'bad' : 'sub'} style={{ marginTop: '8px' }}>
          {message.text}
        </p>
      )}
      {failed && (
        <p role="alert" className="sub" style={{ marginTop: '8px' }}>
          기록을 불러오지 못했어요.{' '}
          <button type="button" className="txt" onClick={() => setTries(tries + 1)}>
            다시 불러오기
          </button>
        </p>
      )}
      {changes?.length === 0 && (
        <p className="sub" style={{ marginTop: '8px' }}>
          아직 고친 것이 없어요.
        </p>
      )}
      {!!changes?.length && (
        <ul className="chg">
          {changes.map((c) => (
            <li key={c.id} className="mer">
              <span style={{ flex: '1', minWidth: '0' }}>
                <strong>
                  {FIELDS[c.field]}: {show(c.field, c.before)} → {show(c.field, c.after)}
                </strong>
                <span className="cap">
                  {when.format(new Date(c.changedAt))}, {c.who ?? '탈퇴한 관리자'}
                  {c.masked && '. 위치를 숨기면서 지운 주소라 되돌릴 수 없어요'}
                </span>
              </span>
              {c.canUndo && (
                <button
                  type="button"
                  className="txt"
                  disabled={sending}
                  aria-label={`${FIELDS[c.field]}: ${show(c.field, c.before)}(으)로 되돌리기`}
                  onClick={() => undo(c)}
                >
                  되돌리기
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      {asking && (
        <AskDialog
          title="그 뒤에 또 고친 값이에요"
          text={`되돌리면 나중에 고친 것도 사라지고 ‘${show(asking.field, asking.before)}’(으)로 바뀌어요. 그래도 되돌릴까요?`}
          yes="되돌리기"
          onYes={() => undo(asking, true)}
          onClose={() => setAsking(undefined)}
        />
      )}
    </section>
  );
}
