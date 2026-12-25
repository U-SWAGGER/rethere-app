// 메시지 작성(#47)의 기본 문구와 안내. 모양은 디자인을 따른다. 금액은 서버가 계산한 값만 쓴다

export const KAKAO_LIMIT = 200;

export const KINDS = [
  { kind: 'cost', label: '여행 경비 정산' },
  { kind: 'plan', label: '여행 일정 공유' },
  { kind: 'meet', label: '집합 시간과 장소' },
  { kind: 'pack', label: '준비물' },
  { kind: 'change', label: '일정과 장소 변경' },
  { kind: 'free', label: '자유 메시지' },
] as const;
export type Kind = (typeof KINDS)[number]['kind'];

export type MessageTrip = {
  title: string;
  startDate: string; // 2026-12-20
  endDate: string;
  // 날짜마다 장소 이름만 넣는다. 받은 사람이 보면 안 되는 것(볼 수 없는 장소, 숙소, 주소)은 부르는 쪽이 뺀다
  days: string[][];
  expenses: { name: string; amount: number }[];
  // 낸 사람이 비어 있는 지출이 있으면 transfers가 비어 있다
  settlement: {
    total: number;
    memberCount: number;
    perPerson: number;
    transfers: { from: string; to: string; amount: number }[];
  };
  // 주소가 없으면 그 줄을 넣지 않는다
  planUrl?: string;
  settleUrl?: string;
};

const won = (amount: number) => `${amount.toLocaleString('ko-KR')}원`;
const day = (date: string) => `${+date.slice(5, 7)}월 ${+date.slice(8)}일`;

const period = ({ startDate: start, endDate: end }: MessageTrip) => {
  if (start === end) return day(start);
  return `${day(start)} – ${start.slice(0, 7) === end.slice(0, 7) ? `${+end.slice(8)}일` : day(end)}`;
};

function costMessage(trip: MessageTrip) {
  const { total, memberCount, perPerson, transfers } = trip.settlement;
  const list = trip.expenses.map((e) => `- ${e.name} ${won(e.amount)}\n`).join('');
  let send = '';
  if (transfers.length) send = `\n\n${transfers.map((t) => `${t.from} → ${t.to} ${won(t.amount)}`).join('\n')}`;
  else if (total > 0 && memberCount > 1) send = `\n한 사람당 ${won(perPerson)}`;
  const link = trip.settleUrl ? `\n\n정산 내역 ${trip.settleUrl}` : '';

  const write = (expenses: string) =>
    `${trip.title} 경비 정산이에요.\n${period(trip)}\n\n${expenses}총 지출 ${won(total)}${send}\n\n보낼 계좌: ${link}`;
  const full = write(list);
  return full.length > KAKAO_LIMIT ? write('') : full;
}

function planMessage(trip: MessageTrip) {
  const days = trip.days.map((places, i) => `${i + 1}일: ${places.join(', ') || '자유 시간'}`).join('\n');
  const link = trip.planUrl ? `\n\n일정 보기 ${trip.planUrl}` : '';
  return `${trip.title} 일정이에요.\n${period(trip)}\n\n${days}${link}`;
}

export function basicMessage(kind: Kind, trip: MessageTrip): string {
  switch (kind) {
    case 'cost':
      return costMessage(trip);
    case 'plan':
      return planMessage(trip);
    case 'meet':
      return `${trip.title} 집합 안내예요.\n\n날짜: ${day(trip.startDate)}\n시간: \n장소: \n\n늦을 것 같으면 미리 알려 주세요.`;
    case 'pack':
      return `${trip.title} 준비물이에요.\n\n- 신분증\n- 편한 신발\n- 보조 배터리\n- 각자 필요한 약\n\n빠진 것이 있으면 알려 주세요.`;
    case 'change':
      return `${trip.title} 일정이 바뀌었어요.\n\n바뀌기 전: \n바뀐 뒤: \n이유: \n\n확인하면 답장 부탁해요.`;
    case 'free':
      return '';
  }
}

/** "시간: "처럼 아직 채우지 않은 줄의 이름 */
export const blanks = (text: string) =>
  text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => /[^\s:]:$/.test(line))
    .map((line) => line.slice(0, -1).trim());
