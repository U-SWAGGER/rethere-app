import { useId, useRef, useState } from 'react';
import type { FormEvent, ReactNode } from 'react';
import { useNavigate } from 'react-router';
import { useAsMember, useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import { Button, Dialog } from '@/shared/ui';
import styles from './CopyTrip.module.css';

/**
 * 공유받은 여행과 여행 기록의 "내 일정으로 담기" 단추와 창. path는 /api/shared/{키}나 /api/logs/{키}다. 로그인하고 돌아오면 다시 누른다.
 * 단추는 폭에 따라 자리가 바뀌므로, 창은 단추와 떼어 늘 같은 자리에 그린다. 함께 옮기면 휴대폰을 돌릴 때 창이 닫힌다 (#358)
 */
export function useCopyTrip(path: string): [ReactNode, ReactNode] {
  const asMember = useAsMember();
  const button = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);

  const close = () => {
    setOpen(false);
    // 그사이 단추의 자리가 바뀌었으면 브라우저는 처음 누른 단추를 찾지 못한다
    button.current?.focus();
  };

  return [
    <Button ref={button} look="ink" onClick={() => asMember(() => setOpen(true), '내 일정으로 담으려면')}>
      내 일정으로 담기
    </Button>,
    open && <CopyDialog path={path} onClose={close} />,
  ];
}

const FAILED: Record<number, string> = {
  400: '쓸 수 없는 날짜예요. 다시 골라 주세요.',
  404: '그사이 지워진 여행이에요.',
  409: '지금은 담을 수 있는 촬영지가 없어요.',
};

function CopyDialog({ path, onClose }: { path: string; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const id = useId();
  const { openLogin } = useAuth();
  const navigate = useNavigate();
  const [start, setStart] = useState('');
  const [error, setError] = useState<{ text: string; field?: boolean }>();
  const [busy, setBusy] = useState(false);

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    if (!start) return setError({ text: '가는 날을 골라 주세요.', field: true });
    setBusy(true);
    try {
      const trip = await api<{ id: number }>(`${path}/copy`, 'POST', { startDate: start });
      // 쉬는 날과 겹치는 곳은 여행 화면이 알려준다
      navigate(`/trips/${trip.id}`);
    } catch (e) {
      setBusy(false);
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        ref.current?.close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else setError({ text: FAILED[status] ?? '담지 못했어요. 잠시 뒤에 다시 눌러 주세요.', field: status === 400 });
    }
  };

  return (
    <Dialog ref={ref} title="언제 떠나나요?" onClose={onClose}>
      <form className={styles.form} onSubmit={save} noValidate>
        <p>이 페이지에 나온 곳과 일정 순서만 가져와요. 담은 일정을 수정해도 원래 일정은 바뀌지 않아요.</p>
        <p>시간, 메모, 없어진 촬영지는 가져오지 않아요.</p>
        <label htmlFor={id}>가는 날</label>
        <input
          id={id}
          type="date"
          aria-invalid={!!error?.field}
          value={start}
          onChange={(e) => {
            setStart(e.target.value);
            setError(undefined);
          }}
        />
        {error && (
          <p role="alert" className={styles.error}>
            {error.text}
          </p>
        )}
        <Button look="ink" type="submit" disabled={busy}>
          담기
        </Button>
      </form>
    </Dialog>
  );
}
