import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api } from '@/shared/api';
import type { Friends } from '@/shared/api';
import { Icon } from '@/shared/ui';
import type { IconName } from '@/shared/ui';
import styles from './MyInfo.module.css';

// 내 정보에서 가는 화면. 저장한 곳과 내 기록은 PC의 머리말에 늘 보여서 휴대폰에서만 보여준다
export default function Shortcuts({ narrow }: { narrow: boolean }) {
  const [friends, setFriends] = useState<Friends['list']>();

  // 친구 수를 못 읽어도 내 정보는 쓸 수 있다
  useEffect(() => {
    api<Friends>('/api/friends').then((f) => setFriends(f.list), () => {});
  }, []);

  const count = (state: string) => friends?.filter((f) => f.state === state).length ?? 0;
  const received = count('RECEIVED');
  const links: [string, IconName, string, string?][] = [
    ['/friends', 'users', '친구', friends && `${count('FRIEND')}명${received ? `, 받은 요청 ${received}건` : ''}`],
  ];
  if (narrow) links.unshift(['/records/saved', 'bookmark', '저장한 곳'], ['/records', 'notebook-pen', '내 기록']);

  return (
    <nav className={styles.links} aria-label="내 정보에서 가는 화면">
      {links.map(([to, icon, text, note]) => (
        <Link key={to} to={to}>
          <Icon name={icon} size={21} />
          <span>{text}</span>
          {note && <small>{note}</small>}
          <Icon name="chevron-right" size={18} />
        </Link>
      ))}
    </nav>
  );
}
