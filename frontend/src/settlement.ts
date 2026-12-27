// 정산 상세(#46)에 보여줄 글. 금액과 끝났는지는 서버가 정한다 (docs/18)

export type CheckType = 'SENT' | 'RECEIVED';

export type Transfer = {
  fromId: number;
  toId: number;
  amount: number;
  sent: boolean;
  received: boolean;
  done: boolean;
  // 두 사람 가운데 누를 수 있는 사람이 있다
  checkable: boolean;
};

// 정산이 바뀌어 풀린 확인. 거래 내역이 아니라 마지막으로 누른 것 하나다
export type PreviousCheck = {
  fromId: number;
  fromName: string;
  toId: number;
  toName: string;
  type: CheckType;
  amount: number;
  checkedAt: string;
};

// GET /api/trips/{id}/settlement. 번호는 모두 사용자가 아니라 일행의 번호다
export type Settlement = {
  revision: number;
  state: 'MISSING_PAYERS' | 'NOTHING_TO_SEND' | 'IN_PROGRESS' | 'UNCHECKABLE_LEFT' | 'DONE';
  total: number;
  memberCount: number;
  perPerson: number;
  missingPayers: number;
  // 정산에서 빠졌으면 members에 없다
  me: number;
  members: { id: number; name: string; status: 'NAME_ONLY' | 'JOINED' | 'LEFT' }[];
  transfers: Transfer[];
  previousChecks: PreviousCheck[];
};

export const won = (amount: number) => `${amount.toLocaleString('ko-KR')}원`;

/** 사람별 칸 위에 한 줄로 알릴 것 */
export function notice(s: Omit<Settlement, 'transfers'>): string | undefined {
  switch (s.state) {
    case 'MISSING_PAYERS':
      return `한 사람당 ${won(s.perPerson)}이에요. 낸 사람이 비어 있는 지출이 ${s.missingPayers}건 있어 누가 보낼지는 아직 계산하지 않았어요.`;
    case 'NOTHING_TO_SEND':
      return s.total ? '정산할 금액이 없습니다' : '아직 적은 지출이 없어요.';
    case 'UNCHECKABLE_LEFT':
      return '앱에서 누를 수 있는 확인은 모두 끝났어요. 남은 송금은 서로 직접 확인해 주세요.';
    case 'DONE':
      return '정산 완료';
    case 'IN_PROGRESS':
      return undefined;
  }
}

function progress(t: Transfer, senderJoined: boolean) {
  if (t.received) return '받은 사람이 확인했어요';
  if (t.done) return '받을 사람이 확인할 수 없어 보낸 확인만으로 끝났어요';
  if (!t.checkable) return '두 사람 모두 앱에서 확인할 수 없어요';
  if (t.sent) return '보냈다고 했어요. 받은 사람의 확인을 기다려요';
  return senderJoined ? '아직 보내지 않았어요' : '보낼 사람이 누를 수 없어, 받은 사람이 확인하면 끝나요';
}

/** 사람마다 한 칸. 내 칸이 맨 위이고, 내 칸의 줄에만 누를 것(action)이 있다. */
export function cards(s: Settlement) {
  const member = new Map(s.members.map((m) => [m.id, m]));
  return s.members
    .map((m) => {
      const mine = s.transfers.filter((t) => t.fromId === m.id || t.toId === m.id);
      // 한 사람은 보내기만 하거나 받기만 한다
      const sends = mine[0]?.fromId === m.id;
      return {
        ...m,
        me: m.id === s.me,
        sum: mine.length ? `${sends ? '보낼 돈' : '받을 돈'} ${won(mine.reduce((sum, t) => sum + t.amount, 0))}` : '',
        lines: mine.map((t) => ({
          transfer: t,
          title: sends ? `${member.get(t.toId)!.name}에게 보낼 금액` : `${member.get(t.fromId)!.name}에게 받을 돈`,
          note: progress(t, member.get(t.fromId)!.status === 'JOINED'),
          action:
            m.id !== s.me
              ? undefined
              : sends
                ? { type: 'SENT' as const, on: t.sent, label: '송금 완료' }
                : { type: 'RECEIVED' as const, on: t.received, label: '받았어요' },
        })),
      };
    })
    .sort((a, b) => Number(b.me) - Number(a.me));
}

/** 나와 주고받은 것 가운데 풀린 확인. 내가 누른 것(own)만 지울 수 있다. */
export function myPrevious({ me, previousChecks }: Settlement) {
  return previousChecks
    .filter((c) => c.fromId === me || c.toId === me)
    .map((c) => {
      const sent = c.type === 'SENT';
      const own = (sent ? c.fromId : c.toId) === me;
      const what = `${won(c.amount)}을 ${sent ? '보냈다고' : '받았다고'} 표시했어요`;
      return {
        check: c,
        own,
        text: own ? `${sent ? c.toName : c.fromName}에게 ${what}` : `${sent ? c.fromName : c.toName} 님이 ${what}`,
      };
    });
}
