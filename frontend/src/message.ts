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
  id: number;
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

const period = ({ startDate: start, endDate: end }: Pick<MessageTrip, 'startDate' | 'endDate'>) => {
  if (start === end) return day(start);
  return `${day(start)} – ${start.slice(0, 7) === end.slice(0, 7) ? `${+end.slice(8)}일` : day(end)}`;
};

type Sum = Pick<MessageTrip, 'title' | 'startDate' | 'endDate' | 'settlement'>;

const costTitle = (trip: Sum) => `${trip.title} 경비 정산이에요.\n${period(trip)}`;

function costSum({ total, memberCount, perPerson, transfers }: MessageTrip['settlement']) {
  let send = '';
  if (transfers.length) send = `\n\n${transfers.map((t) => `${t.from} → ${t.to} ${won(t.amount)}`).join('\n')}`;
  else if (total > 0 && memberCount > 1) send = `\n한 사람당 ${won(perPerson)}`;
  return `총 지출 ${won(total)}${send}`;
}

const settleLine = (trip: MessageTrip) => trip.settleUrl && `정산 내역 ${trip.settleUrl}`;
const planLine = (trip: MessageTrip) => trip.planUrl && `일정 보기 ${trip.planUrl}`;
const last = (line?: string) => (line ? `\n\n${line}` : '');

function costMessage(trip: MessageTrip) {
  const list = trip.expenses.map((e) => `- ${e.name} ${won(e.amount)}\n`).join('');
  const write = (expenses: string) =>
    `${costTitle(trip)}\n\n${expenses}${costSum(trip.settlement)}\n\n보낼 계좌: ${last(settleLine(trip))}`;
  const full = write(list);
  return full.length > KAKAO_LIMIT ? write('') : full;
}

function planMessage(trip: MessageTrip) {
  const days = trip.days.map((places, i) => `${i + 1}일: ${places.join(', ') || '자유 시간'}`).join('\n');
  return `${trip.title} 일정이에요.\n${period(trip)}\n\n${days}${last(planLine(trip))}`;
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

/** 카카오톡으로 보낼 것. path는 단추와 글을 누르면 열리는 우리 주소다 */
export type KakaoMessage = { text: string; path: string; button: string };

/**
 * 글 상자의 글을 카카오톡에 맞춘다. 기본 문구의 링크 줄은 글에서 빼고 단추로 붙인다 (docs/02).
 * 링크 줄을 지운 글에는 그 링크를 붙이지 않는다. 일행만 보는 여행 화면을 연다.
 */
export function toKakao(text: string, trip: MessageTrip): KakaoMessage {
  const links = [
    { line: settleLine(trip), url: trip.settleUrl, button: '정산 내역 보기' },
    { line: planLine(trip), url: trip.planUrl, button: '일정 보기' },
  ];
  const lines = text.split('\n');
  for (const { line, url, button } of links) {
    const at = line ? lines.findIndex((l) => l.trim() === line) : -1;
    if (at < 0) continue;
    const rest = [lines.slice(0, at).join('\n').trimEnd(), ...lines.slice(at + 1)].join('\n').trim();
    return { text: rest || text, path: new URL(url!).pathname, button };
  }
  return { text, path: `/trips/${trip.id}`, button: '여행 보기' };
}

/** 정산 상세에서 바로 보내는 글. 고칠 수 없는 곳이라 계좌 칸을 두지 않는다. 200자가 넘으면 보낼 돈 대신 한 사람당 금액을 적는다 */
export function settlementToKakao(trip: Sum & { id: number }): KakaoMessage {
  const write = (settlement: Sum['settlement']) => `${costTitle(trip)}\n\n${costSum(settlement)}`;
  const full = write(trip.settlement);
  return {
    text: full.length > KAKAO_LIMIT ? write({ ...trip.settlement, transfers: [] }) : full,
    path: `/trips/${trip.id}/settlement`,
    button: '정산 내역 보기',
  };
}

/** "시간: "처럼 아직 채우지 않은 줄의 이름 */
export const blanks = (text: string) =>
  text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => /[^\s:]:$/.test(line))
    .map((line) => line.slice(0, -1).trim());
