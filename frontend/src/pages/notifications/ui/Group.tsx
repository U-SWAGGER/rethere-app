import { Link } from 'react-router';
import { useNotifications } from '@/features/notifications';
import type { Notification } from '@/shared/api';
import { MAIL } from '@/shared/config';
import { Icon } from '@/shared/ui';
import type { IconName } from '@/shared/ui';
import { notificationText } from '../model/notificationText';
import styles from './Notifications.module.css';

const ICONS: Record<Notification['type'], IconName> = {
  FRIEND_REQUEST: 'user',
  TRIP_INVITE: 'route',
  TRIP_JOINED: 'users',
  TRIP_EDITED: 'pencil',
  TRIP_HANDED_OVER: 'route',
  EDIT_REQUESTED: 'users',
  EDIT_APPROVED: 'users',
  REVIEW_REQUEST: 'notebook-pen',
  ANNIVERSARY: 'star',
  REQUEST_DONE: 'map-pin',
  REQUEST_CLOSED: 'map-pin',
  NEWS: 'bell',
  NEWS_AGREED: 'bell',
};

type Props = { title: string; list: Notification[]; date: (n: Notification) => string };

// 오늘 온 알림이나 지난 알림. 없으면 제목도 보이지 않는다
export default function Group({ title, list, date }: Props) {
  const { markRead } = useNotifications();
  if (!list.length) return null;
  return (
    <section>
      <h2>{title}</h2>
      <ul>
        {list.map((n) => {
          const text = notificationText(n);
          return (
            <li key={n.id}>
              {/* 읽음으로 바꾸지 못해도 화면은 옮긴다. 다음에 다시 누르면 된다 */}
              <Link className={styles.row} to={text.to} onClick={() => !n.read && markRead([n.id]).catch(() => {})}>
                <span className={styles.icon} data-new={!n.read}>
                  <Icon name={ICONS[n.type]} size={21} />
                </span>
                <span className={styles.text}>
                  <strong>
                    {!n.read && <span className={styles.hidden}>읽지 않음. </span>}
                    {text.title}
                  </strong>
                  {text.note && <span>{text.note}</span>}
                  <small>{date(n)}</small>
                </span>
              </Link>
              {n.type === 'NEWS' && (
                // 보낸 곳과 거부하는 방법을 소식마다 적는다 (정보통신망법 제50조 4항)
                <p className={styles.sender}>
                  U-SWAGGER 팀({MAIL})이 보냈어요.{' '}
                  <Link to="/me" aria-label="새 소식 그만 받기">
                    그만 받기
                  </Link>
                </p>
              )}
            </li>
          );
        })}
      </ul>
    </section>
  );
}
