import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { closedDaysText, stateText } from '@/entities/place';
import { hasSpot } from '@/entities/trip';
import type { TripPlace } from '@/shared/api';
import { metersBetween } from '@/shared/lib';
import { Icon } from '@/shared/ui';
import { KIND, nameOf } from '../model/draft';
import parts from './Parts.module.css';
import styles from './PlanRow.module.css';

type Props = {
  item: TripPlace;
  next?: TripPlace;
  onDrop: () => void;
  onEdit: () => void;
  /** 없으면 맨 위나 맨 아래라서 옮길 수 없다 */
  onUp?: () => void;
  onDown?: () => void;
  /** 열린 수정 칸 */
  children: ReactNode;
};

// 일정 한 줄. 끌어서 옮기는 방법은 디자인이 정해지면 더한다. 지금 단추는 키보드로도 누를 수 있다
export default function PlanRow({ item, next, onDrop, onEdit, onUp, onDown, children }: Props) {
  // 날짜를 안 정한 곳은 가는 순서가 아니라서 거리를 적지 않는다
  const gap = item.day !== null && next && hasSpot(item) && hasSpot(next) ? metersBetween(item, next) / 1000 : 0;
  return (
    <li>
      <div className={styles.card} data-gone={item.visitState === 'GONE'}>
        {item.hidden ? (
          <strong className={styles.hidden}>볼 수 없는 장소</strong>
        ) : item.kind === 'PLACE' ? (
          <>
            <Link to={`/places/${item.placeId}`}>{item.name}</Link>
            <small>{stateText({ visitState: item.visitState!, access: item.access! })}</small>
            {item.visitState !== 'GONE' && (
              <small>{item.closedDays ? `쉬는 날: ${closedDaysText(item.closedDays)}` : '휴무일 정보 없음'}</small>
            )}
            {item.warnings.includes('CLOSED') && <small className={styles.closed}>이날은 쉬는 날이에요</small>}
          </>
        ) : (
          <>
            <strong>{item.name}</strong>
            <small>{KIND[item.kind]}</small>
          </>
        )}
        {item.memo && <p>{item.memo}</p>}
        <div className={styles.tools}>
          <span className={styles.time}>{item.time ?? '시간 미정'}</span>
          <button
            type="button"
            id={`up-${item.id}`}
            className={parts.icon}
            aria-label={`${nameOf(item)}, 위로`}
            disabled={!onUp}
            onClick={onUp}
          >
            <Icon name="arrow-up" size={19} />
          </button>
          <button
            type="button"
            id={`down-${item.id}`}
            className={parts.icon}
            aria-label={`${nameOf(item)}, 아래로`}
            disabled={!onDown}
            onClick={onDown}
          >
            <Icon name="arrow-down" size={19} />
          </button>
          {item.hidden ? (
            <button type="button" className={parts.text} onClick={onDrop}>
              일정에서 빼기
            </button>
          ) : (
            <button
              type="button"
              id={`edit-${item.id}`}
              className={parts.text}
              aria-label={`${nameOf(item)} 수정`}
              aria-expanded={!!children}
              onClick={onEdit}
            >
              수정
            </button>
          )}
        </div>
        {children}
      </div>
      {gap >= 0.05 && (
        <p className={styles.gap}>
          {next!.name}까지 직선거리 {gap.toFixed(1)}km
        </p>
      )}
    </li>
  );
}
