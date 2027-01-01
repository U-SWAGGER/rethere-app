import { useState } from 'react';
import { useMember } from '@/entities/user';
import { useNotifications } from '@/features/notifications';
import { ago, monthDay } from '@/shared/lib';
import { Button, Notice } from '@/shared/ui';
import { byDay } from '../model/notificationText';
import Group from './Group';
import styles from './Notifications.module.css';

// 알림함. 볼 수 없게 된 여행이나 취소된 요청은 서버가 빼고 준다
export function Notifications() {
  const me = useMember();
  const { list, failed, reload, markRead } = useNotifications();
  const [error, setError] = useState(false);
  if (!me) return null;

  const unread = list?.filter((n) => !n.read).map((n) => n.id) ?? [];
  const { today, past } = byDay(list ?? []);
  const readAll = () => {
    setError(false);
    markRead(unread).catch(() => setError(true));
  };

  return (
    <div className={styles.page}>
      <title>알림 | Re:There</title>
      <meta name="robots" content="noindex" />
      <div className={styles.head}>
        <h1>알림</h1>
        {unread.length > 0 && (
          <button type="button" onClick={readAll}>
            모두 읽음
          </button>
        )}
      </div>
      {error && (
        <p role="alert" className={styles.error}>
          읽음으로 바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.
        </p>
      )}
      {!list &&
        (failed ? (
          <Notice alert title="알림을 불러오지 못했어요" action={<Button onClick={() => void reload()}>다시 불러오기</Button>}>
            잠시 뒤에 다시 시도해 주세요.
          </Notice>
        ) : (
          <p role="status" className={styles.wait}>
            불러오고 있어요.
          </p>
        ))}
      {list?.length === 0 && <Notice title="아직 온 알림이 없어요">친구와 여행 소식이 오면 여기에 모아 드려요.</Notice>}
      <Group title="오늘" list={today} date={(n) => ago(n.at)} />
      <Group title="지난 알림" list={past} date={(n) => monthDay(new Date(n.at).toLocaleDateString('sv-SE'))} />
    </div>
  );
}
