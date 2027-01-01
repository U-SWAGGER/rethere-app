import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';

// 공유받은 여행과 여행 기록의 "내 일정으로 담기". path는 /api/shared/{키}나 /api/logs/{키}다. 로그인하고 돌아오면 다시 누른다
export default function CopyTrip({ path }: { path: string }) {
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);

  const start = () => {
    if (me?.joined) setOpen(true);
    else if (me) navigate('/join');
    else openLogin();
  };
  return (
    <>
      <button type="button" className="btn pri" onClick={start}>
        내 일정으로 담기
      </button>
      {open && <CopyDialog path={path} onClose={() => setOpen(false)} />}
    </>
  );
}

function CopyDialog({ path, onClose }: { path: string; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const { openLogin } = useAuth();
  const navigate = useNavigate();
  const [start, setStart] = useState('');
  const [error, setError] = useState<{ text: string; field?: boolean }>();
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    if (!start) return setError({ text: '가는 날을 골라 주세요.', field: true });
    setBusy(true);
    try {
      const { id } = await api<{ id: number }>(`${path}/copy`, 'POST', {
        startDate: start,
      });
      // 쉬는 날과 겹치는 곳은 여행 화면이 알려준다
      navigate(`/trips/${id}`);
    } catch (e) {
      setBusy(false);
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        ref.current?.close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else if (status === 400) setError({ text: '쓸 수 없는 날짜예요. 다시 골라 주세요.', field: true });
      else if (status === 404) setError({ text: '그사이 지워진 여행이에요.' });
      else if (status === 409) setError({ text: '지금은 담을 수 있는 촬영지가 없어요.' });
      else setError({ text: '담지 못했어요. 잠시 뒤에 다시 눌러 주세요.' });
    }
  };

  return (
    <dialog ref={ref} className="dlg" aria-label="내 일정으로 담기" onClose={onClose}>
      <form onSubmit={save} noValidate>
        <div style={{ marginBottom: '14px', display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
          <h2 className="h2" style={{ fontSize: '23px' }}>
            언제 떠나나요?
          </h2>
          <button
            type="button"
            className="ib"
            style={{ flex: 'none', margin: '-6px -8px 0 0' }}
            aria-label="닫기"
            onClick={() => ref.current?.close()}
          >
            <svg
              width="22"
              height="22"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M6 6l12 12M18 6 6 18" />
            </svg>
          </button>
        </div>
        <p className="sub">이 페이지에 나온 곳과 일정 순서만 가져와요. 담은 일정을 수정해도 원래 일정은 바뀌지 않아요.</p>
        <p className="cap" style={{ marginTop: '4px' }}>
          시간, 메모, 없어진 촬영지는 가져오지 않아요.
        </p>
        <label className="lab" htmlFor="copy-start" style={{ marginTop: '18px' }}>
          가는 날
        </label>
        <input
          id="copy-start"
          type="date"
          className="fld"
          aria-invalid={!!error?.field}
          value={start}
          onChange={(e) => {
            setStart(e.target.value);
            setError(undefined);
          }}
        />
        {error && (
          <p role="alert" className="bad" style={{ marginTop: '10px' }}>
            {error.text}
          </p>
        )}
        <button className="btn pri" type="submit" style={{ width: '100%', marginTop: '18px' }} disabled={busy}>
          담기
        </button>
      </form>
    </dialog>
  );
}
