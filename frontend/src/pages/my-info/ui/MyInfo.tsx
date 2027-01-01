import { useState } from 'react';
import { useNavigate } from 'react-router';
import { useAuth, useMember } from '@/entities/user';
import { useNarrow } from '@/shared/lib';
import { Button, Icon } from '@/shared/ui';
import styles from './MyInfo.module.css';
import MyRequests from './MyRequests';
import Profile from './Profile';
import QuitDialog from './QuitDialog';
import { NotificationSettings, UsageSettings } from './Settings';
import Shortcuts from './Shortcuts';

// 내 정보
export function MyInfo() {
  const me = useMember();
  const { logout } = useAuth();
  const navigate = useNavigate();
  const narrow = useNarrow(700);
  const [failed, setFailed] = useState(false);
  const [quitting, setQuitting] = useState(false);

  if (!me) return null;

  const leave = () => {
    setFailed(false);
    logout().then(
      () => navigate('/'),
      () => setFailed(true),
    );
  };

  // 휴대폰에서는 가는 화면이 먼저다. 보이는 차례와 키보드의 차례가 같게 CSS가 아니라 여기서 바꾼다
  const columns = [
    <div key="settings">
      <NotificationSettings />
      <UsageSettings />
    </div>,
    <div key="links">
      <Shortcuts narrow={narrow} />
      <MyRequests />
    </div>,
  ];
  if (narrow) columns.reverse();

  return (
    <div className={styles.page}>
      <title>내 정보 | Re:There</title>
      <meta name="robots" content="noindex" />
      <Profile me={me} />
      <div className={styles.columns}>{columns}</div>
      <div>
        <div className={styles.leave}>
          <Button onClick={leave}>
            <Icon name="log-out" size={18} />
            로그아웃
          </Button>
          <button type="button" className={styles.quit} onClick={() => setQuitting(true)}>
            회원 탈퇴
          </button>
        </div>
        {failed && (
          <p role="alert" className={styles.error}>
            로그아웃하지 못했어요. 잠시 뒤에 다시 눌러 주세요.
          </p>
        )}
      </div>
      {quitting && <QuitDialog onClose={() => setQuitting(false)} />}
    </div>
  );
}
