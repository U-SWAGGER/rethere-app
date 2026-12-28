import { useCallback, useEffect, useRef, useState } from 'react';
import { api, ApiError } from '../api';
import type { Expense, TripDetail } from '../api';
import { countDays } from '../dates';
import type { MessageTrip } from '../message';
import { namesToShare } from '../route';
import { withNames } from '../settlement';
import type { Settlement } from '../settlement';
import MessageComposer from './MessageComposer';
import type { CostState, Writing } from './MessageComposer';
import TripExpenses from './TripExpenses';

const NOTHING: Pick<MessageTrip, 'expenses' | 'settlement'> = {
  expenses: [],
  settlement: { total: 0, memberCount: 0, perPerson: 0, transfers: [] },
};

/** 버전이 같은 지출 목록과 정산. 송금의 번호는 이름으로 바꿨다 */
export type Cost = {
  items: Expense[];
  settlement: Omit<Settlement, 'transfers'> & Pick<MessageTrip['settlement'], 'transfers'>;
};

// 지출 목록과 정산을 따로 받는다. 그사이에 지출이 바뀌면 버전이 달라서 다시 받는다 (docs/18)
async function loadCost(tripId: number): Promise<Cost> {
  for (let i = 0; i < 3; i++) {
    const [list, settlement] = await Promise.all([
      api<{ revision: number; items: Expense[] }>(`/api/trips/${tripId}/expenses`),
      api<Settlement>(`/api/trips/${tripId}/settlement`),
    ]);
    if (list.revision !== settlement.revision) continue;
    return { items: list.items, settlement: withNames(settlement) };
  }
  throw new Error('받는 동안 지출이 계속 바뀐다');
}

type Props = { trip: TripDetail; writing: Writing; onWrite: (next: Writing) => void };

// 여행 화면의 "정산과 메시지"
export default function TripCosts({ trip, writing, onWrite }: Props) {
  const [cost, setCost] = useState<Cost>();
  const [state, setState] = useState<CostState>('loading');
  const latest = useRef(0);

  // 지출을 바꿀 때마다 보낼 돈과 메시지의 금액을 새로 받는다. 늦게 온 옛 응답은 버린다
  const refresh = useCallback(async () => {
    const turn = ++latest.current;
    setState('loading');
    try {
      const next = await loadCost(trip.id);
      if (turn !== latest.current) return;
      setCost(next);
      setState('ready');
    } catch (e) {
      if (turn !== latest.current) return;
      // 옛 금액으로 보내지 않게 지운다
      setCost(undefined);
      setState(e instanceof ApiError && e.status === 409 ? 'blocked' : 'failed');
    }
  }, [trip.id]);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  // 보기 링크는 끌 수 없어서, 만든 사람이 "여행 일정 공유"를 골랐을 때만 만든다. 이미 만들었으면 같은 것이 온다
  const [planKey, setPlanKey] = useState<string>();
  const [planFailed, setPlanFailed] = useState(false);
  const needsPlan = trip.owner && writing.kind === 'plan' && !planKey && !planFailed;
  useEffect(() => {
    if (!needsPlan) return;
    let open = true;
    api<{ key: string }>(`/api/trips/${trip.id}/share`, 'POST').then(
      (link) => open && setPlanKey(link.key),
      () => open && setPlanFailed(true),
    );
    return () => {
      open = false;
    };
  }, [needsPlan, trip.id]);
  const plan = !trip.owner ? 'none' : planKey ? 'ready' : planFailed ? 'failed' : 'loading';

  const days = Array.from({ length: countDays(trip.startDate, trip.endDate) }, (_, i) => namesToShare(trip.places, i + 1));

  // 메시지는 먼저 적은 것부터다
  const message = cost ? { expenses: cost.items.toReversed(), settlement: cost.settlement } : NOTHING;

  return (
    <div className="tpg">
      <TripExpenses
        key={`expenses-${trip.id}`}
        tripId={trip.id}
        cost={cost}
        loading={state === 'loading'}
        onChange={refresh}
      />
      <MessageComposer
        key={`message-${trip.id}`}
        trip={{
          ...trip,
          ...message,
          days,
          planUrl: planKey && `${location.origin}/shared/${planKey}`,
          settleUrl: `${location.origin}/trips/${trip.id}/settlement`,
        }}
        cost={state}
        plan={plan}
        writing={writing}
        onWrite={onWrite}
        onRetry={refresh}
        onRetryPlan={() => setPlanFailed(false)}
      />
    </div>
  );
}
