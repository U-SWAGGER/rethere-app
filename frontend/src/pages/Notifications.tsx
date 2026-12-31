import { Fragment, useState } from 'react';
import { Link } from 'react-router';
import type { Notification } from '../api';
import { useMember } from '../auth';
import { ago, monthDay } from '../dates';
import { byDay, notificationText } from '../notificationText';
import { useNotifications } from '../notifications';
import { MAIL } from '@/shared/config';

// 알림함. 볼 수 없게 된 여행이나 취소된 요청은 서버가 빼고 준다
export default function Notifications() {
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
    <section className="wrap" style={{ paddingTop: '48px', maxWidth: '816px' }}>
      <title>알림 | Re:There</title>
      <meta name="robots" content="noindex" />
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '16px' }}>
        <h1 className="h1">알림</h1>
        {unread.length > 0 && (
          <button type="button" className="txt" onClick={readAll}>
            모두 읽음
          </button>
        )}
      </div>
      {error && (
        <p role="alert" className="bad">
          읽음으로 바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.
        </p>
      )}
      {failed && !list && (
        <div role="alert" style={{ marginTop: '32px' }}>
          <p className="bad">알림을 불러오지 못했어요.</p>
          <button type="button" className="txt" onClick={reload}>
            다시 불러오기
          </button>
        </div>
      )}
      {list?.length === 0 && (
        <p className="sub" style={{ marginTop: '32px' }}>
          아직 온 알림이 없어요.
        </p>
      )}
      <Group title="오늘" list={today} date={(n) => ago(n.at)} />
      <Group title="지난 알림" list={past} date={(n) => monthDay(new Date(n.at).toLocaleDateString('sv-SE'))} />
    </section>
  );
}

type GroupProps = { title: string; list: Notification[]; date: (n: Notification) => string };

function Group({ title, list, date }: GroupProps) {
  const { markRead } = useNotifications();
  if (!list.length) return null;
  return (
    <section style={{ marginTop: '32px' }}>
      <h2 className="h2" style={{ fontSize: '23px', marginBottom: '10px' }}>
        {title}
      </h2>
      {list.map((n) => {
        const text = notificationText(n);
        return (
          <Fragment key={n.id}>
            {/* 읽음으로 바꾸지 못해도 화면은 옮긴다. 다음에 다시 누르면 된다 */}
            <Link className="ntr" to={text.to} onClick={() => !n.read && markRead([n.id]).catch(() => {})}>
              <span className="ntd" data-on={!n.read} />
              <span style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
                <strong style={{ display: 'block', fontWeight: '600' }}>
                  {!n.read && <span className="sr">읽지 않음. </span>}
                  {text.title}
                </strong>
                <span className="sub" style={{ fontSize: '15px' }}>
                  {text.note}
                </span>
              </span>
              <span className="cap" style={{ flex: 'none' }}>
                {date(n)}
              </span>
            </Link>
            {n.type === 'NEWS' && (
              // 보낸 곳과 거부하는 방법을 소식마다 적는다 (정보통신망법 제50조 4항)
              <p className="cap ntf">
                U-SWAGGER 팀({MAIL})이 보냈어요.{' '}
                <Link to="/me" aria-label="새 소식 그만 받기">
                  그만 받기
                </Link>
              </p>
            )}
          </Fragment>
        );
      })}
    </section>
  );
}
