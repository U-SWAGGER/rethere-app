import type { NotificationChange } from '@/shared/api';
import { Button } from '@/shared/ui';
import { longDay, useNotificationSettings } from '../model/useNotificationSettings';
import { useUsageConsent } from '../model/useUsageConsent';
import styles from './MyInfo.module.css';
import Switch from './Switch';

const ITEMS: [keyof NotificationChange, string, string][] = [
  ['reviewRequest', '다녀온 다음 날', '오후 1시에 리뷰를 쓸 곳을 모아 알려 드려요'],
  ['tripEdited', '일행이 일정을 고쳤을 때', '누가 어느 여행을 고쳤는지 알려 드려요'],
  ['news', '새 소식 (광고)', '새 작품이나 이벤트 소식을 보내 드려요. 동의하고 2년이 지나면 저절로 꺼져요'],
];

export function NotificationSettings() {
  const { settings, failed, retry, saving, error, message, change } = useNotificationSettings();
  return (
    <section>
      <h2>알림</h2>
      {settings &&
        ITEMS.map(([key, title, note]) => {
          const on = key === 'news' ? !!settings.newsAgreedAt : settings[key];
          const agreed = key === 'news' && settings.newsAgreedAt ? ` · ${longDay(settings.newsAgreedAt)}에 동의` : '';
          return (
            <Switch
              key={key}
              title={title}
              note={note + agreed}
              label={`${title} 알림`}
              on={on}
              saving={saving}
              onChange={() => change({ [key]: !on })}
            />
          );
        })}
      {!settings && !failed && (
        <p role="status" className={styles.message}>
          불러오고 있어요.
        </p>
      )}
      {failed && (
        <div role="alert" className={styles.failed}>
          <p>알림 설정을 불러오지 못했어요.</p>
          <Button onClick={retry}>다시 불러오기</Button>
        </div>
      )}
      {message && (
        <p role="status" className={styles.message}>
          {message}
        </p>
      )}
      {error && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
    </section>
  );
}

export function UsageSettings() {
  const { on, saving, error, change } = useUsageConsent();
  return (
    <section>
      <h2>이용 기록</h2>
      <Switch
        title="이용 기록 분석"
        note="어느 화면을 몇 번 열었는지 수만 세서 서비스를 고치는 데 써요. 누가 봤는지는 남기지 않고 90일 뒤에 지워요"
        label="이용 기록 분석"
        on={on}
        saving={saving}
        onChange={change}
      />
      {error && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
    </section>
  );
}
