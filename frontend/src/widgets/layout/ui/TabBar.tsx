import { Link, useLocation } from 'react-router';
import { Icon } from '@/shared/ui';
import type { IconName } from '@/shared/ui';
import { tabOf } from '../lib/navigation';
import type { Tab } from '../lib/navigation';
import styles from './TabBar.module.css';

// 커뮤니티는 중간발표에 넣지 않아서 단추만 둔다 [결정, 2026-12-31]. 주소가 없으면 누를 수 없다
const TABS: { tab?: Tab; to?: string; text: string; icon: IconName; solid?: IconName }[] = [
  { tab: 'home', to: '/', text: '홈', icon: 'house', solid: 'house-solid' },
  { tab: 'map', to: '/map', text: '지도', icon: 'map' },
  { tab: 'trips', to: '/records/trips', text: '내 여행', icon: 'route' },
  { text: '커뮤니티', icon: 'messages-square' },
  { tab: 'me', to: '/me', text: '내 정보', icon: 'user' },
];

// 휴대폰의 하단 탭. 700px 이하에서만 보인다
export default function TabBar() {
  const { pathname } = useLocation();
  const on = tabOf(pathname);
  if (!on) return null;
  return (
    <nav className={styles.bar} aria-label="하단 메뉴">
      <i
        className={styles.mark}
        style={{ transform: `translateX(${TABS.findIndex((t) => t.tab === on) * 100}%)` }}
        aria-hidden="true"
      />
      {TABS.map(({ tab, to, text, icon, solid }) =>
        to ? (
          <Link key={text} to={to} aria-label={text} aria-current={tab !== on ? undefined : pathname === to ? 'page' : 'true'}>
            <Icon name={(tab === on && solid) || icon} size={tab === on ? 23 : 26} stroke={tab === on ? 2.3 : 1.8} />
            {tab === on && <span>{text}</span>}
          </Link>
        ) : (
          <button key={text} type="button" disabled aria-label={`${text}, 준비 중`}>
            <Icon name={icon} size={26} />
          </button>
        ),
      )}
    </nav>
  );
}
