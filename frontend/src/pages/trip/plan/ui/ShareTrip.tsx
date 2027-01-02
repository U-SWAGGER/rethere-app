import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import { Button, Dialog } from '@/shared/ui';
import CopyLink from './CopyLink';
import parts from './Parts.module.css';

type Props = { tripId: number; onImage: () => void; onInvite: () => void; onClose: () => void };

// 만든 사람이 보기 링크를 보내는 창
export default function ShareTrip({ tripId, onImage, onInvite, onClose }: Props) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const [key, setKey] = useState<string>();
  const [error, setError] = useState('');

  // 이미 만든 링크가 있으면 같은 것이 온다
  useEffect(() => {
    let open = true;
    api<{ key: string }>(`/api/trips/${tripId}/share`, 'POST').then(
      (link) => open && setKey(link.key),
      (e) => {
        if (!open) return;
        if (e instanceof ApiError && e.status === 401) {
          ref.current?.close();
          openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
        } else setError('링크를 만들지 못했어요. 창을 닫고 다시 열어 주세요.');
      },
    );
    return () => {
      open = false;
    };
  }, [tripId, openLogin]);

  return (
    <Dialog ref={ref} title="여행 공유" onClose={onClose}>
      <div className={parts.field}>
        <strong className={parts.label}>보기 링크</strong>
        <p className={parts.hint}>
          링크를 받은 사람은 누구나 일정을 볼 수 있고, 보낸 뒤에는 끌 수 없어요. 장소에 적은 메모도 보여요. 숙소, 정산, 공유 메모는 보이지 않아요.
        </p>
        <CopyLink label="보기 링크" path={key && `/shared/${key}`} />
        {error && (
          <p role="alert" className={parts.error}>
            {error}
          </p>
        )}
        {key && (
          <Link to={`/shared/${key}`} className={parts.text}>
            받은 사람에게 보이는 화면
          </Link>
        )}
      </div>
      <ul className={parts.rows}>
        <li>
          <span className={parts.grow}>링크 대신 그림으로 보내기</span>
          <Button onClick={onImage}>이미지로 저장</Button>
        </li>
        <li>
          <span className={parts.grow}>함께 수정할 사람 부르기</span>
          <Button onClick={onInvite}>일행 초대</Button>
        </li>
      </ul>
    </Dialog>
  );
}
