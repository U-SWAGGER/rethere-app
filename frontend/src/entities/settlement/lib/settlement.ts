import type { Settlement } from '@/shared/api';

// 정산 상세(#46)에 보여줄 글. 금액은 서버가 정한다 (docs/18)

export const won = (amount: number) => `${amount.toLocaleString('ko-KR')}원`;

/** 사람별 칸 위에 한 줄로 알릴 것. 계산하지 않은 것을 보낼 돈이 없다고 하지 않게 missingPayers를 먼저 본다 */
export function notice(s: Omit<Settlement, 'transfers'> & { transfers: unknown[] }): string | undefined {
  if (s.missingPayers)
    return `한 사람당 ${won(s.perPerson)}이에요. 낸 사람이 비어 있는 지출이 ${s.missingPayers}건 있어 누가 보낼지는 아직 계산하지 않았어요.`;
  if (s.transfers.length) return undefined;
  return s.total ? '정산할 금액이 없습니다' : '아직 적은 지출이 없어요.';
}

/** 송금의 번호를 이름으로 바꾼다 */
export function withNames(s: Settlement) {
  const name = new Map(s.members.map((m) => [m.id, m.name]));
  return { ...s, transfers: s.transfers.map((t) => ({ from: name.get(t.fromId)!, to: name.get(t.toId)!, amount: t.amount })) };
}

/** 사람마다 한 칸. 내 칸이 맨 위이고, 내가 보낼 금액만 복사할 수 있다(copyable). */
export function cards(s: Settlement) {
  const name = new Map(s.members.map((m) => [m.id, m.name]));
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
          title: sends ? `${name.get(t.toId)}에게 보낼 금액` : `${name.get(t.fromId)}에게 받을 돈`,
          copyable: sends && m.id === s.me,
        })),
      };
    })
    .sort((a, b) => Number(b.me) - Number(a.me));
}
