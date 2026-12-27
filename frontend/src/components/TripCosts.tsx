import { useCallback, useEffect, useRef, useState } from 'react';
import { api, ApiError } from '../api';
import type { Expense, TripDetail } from '../api';
import { countDays } from '../dates';
import type { MessageTrip } from '../message';
import { canShare } from '../route';
import type { Settlement } from '../settlement';
import MessageComposer from './MessageComposer';
import type { CostState } from './MessageComposer';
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
    const name = new Map(settlement.members.map((m) => [m.id, m.name]));
    return {
      items: list.items,
      settlement: {
        ...settlement,
        transfers: settlement.transfers.map((t) => ({
          from: name.get(t.fromId)!,
          to: name.get(t.toId)!,
          amount: t.amount,
        })),
      },
    };
  }
  throw new Error('받는 동안 지출이 계속 바뀐다');
}

// 여행 화면의 "정산과 메시지"
export default function TripCosts({ trip }: { trip: TripDetail }) {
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

  const days = Array.from({ length: countDays(trip.startDate, trip.endDate) }, (_, i) =>
    trip.places.filter((p) => p.day === i + 1 && canShare(p)).map((p) => p.name!),
  );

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
        // 보기 링크(planUrl)는 #28에서 더한다
        trip={{ ...trip, ...message, days, settleUrl: `${location.origin}/trips/${trip.id}/settlement` }}
        cost={state}
        onRetry={refresh}
      />
    </div>
  );
}
