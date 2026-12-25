// 날짜별 장소를 그림 한 장으로 그린다 (#49). 색과 크기는 디자인의 것이고, 긴 글은 줄을 바꿔 높이를 늘린다

export type Itinerary = {
  title: string;
  period: string; // 12월 20일 – 22일
  // 장소 이름만 넣는다. 볼 수 없는 장소, 없어진 곳, 촬영지가 아닌 것(숙소, 식사)은 부르는 쪽이 뺀다
  days: { date: string; places: string[] }[];
};

const WIDTH = 1080;
const MARGIN = 80;
const SANS = "'Pretendard Variable', Pretendard, sans-serif";
const FONT = {
  title: `700 68px ${SANS}`,
  period: `400 34px ${SANS}`,
  day: `700 36px ${SANS}`,
  places: `400 36px ${SANS}`,
  logo: "500 40px 'Noto Serif KR', serif",
};
const INK = '#211e1c';
const MUTED = '#6d6860';

type Measure = (text: string, font: string) => number;
type Line = { text: string; font: string; color: string; y: number };

export const placesText = (places: string[]) => places.join(', ') || '자유 시간';

/** 띄어쓰기에서 줄을 바꾼다. 한 낱말이 한 줄보다 길면 글자에서 바꾼다 */
export function wrap(text: string, fits: (line: string) => boolean): string[] {
  const letters = new Intl.Segmenter('ko', { granularity: 'grapheme' });
  const lines = [''];
  const add = (part: string) => {
    const line = lines[lines.length - 1] + part;
    if (!fits(line.trimEnd())) return false;
    lines[lines.length - 1] = line;
    return true;
  };
  for (const word of text.split(/(?<=\s)/)) {
    if (add(word)) continue;
    if (lines[lines.length - 1]) lines.push('');
    if (add(word)) continue;
    for (const { segment } of letters.segment(word)) if (!add(segment)) lines.push(segment);
  }
  return lines.map((line) => line.trimEnd());
}

/** 줄마다 쓸 자리와 그림의 높이 */
export function layout(trip: Itinerary, measure: Measure) {
  const lines: Line[] = [];
  // 첫 줄을 y에 쓰고, 마지막 줄의 y를 돌려준다
  const write = (text: string, font: string, color: string, y: number, lineHeight: number) => {
    const wrapped = wrap(text, (line) => measure(line, font) <= WIDTH - MARGIN * 2);
    wrapped.forEach((line, i) => lines.push({ text: line, font, color, y: y + i * lineHeight }));
    return y + (wrapped.length - 1) * lineHeight;
  };

  let y = write(trip.title, FONT.title, INK, 150, 86);
  y = write(trip.period, FONT.period, MUTED, y + 60, 46) + 110;
  trip.days.forEach(({ date, places }, i) => {
    y = write(`${i + 1}일  ${date}`, FONT.day, INK, y, 54);
    y = write(placesText(places), FONT.places, INK, y + 58, 54) + 142;
  });
  lines.push({ text: 'Re:There', font: FONT.logo, color: INK, y: y + 36 });
  return { lines, height: y + 100 };
}

export async function drawItinerary(trip: Itinerary): Promise<Blob> {
  // 글꼴은 쓰는 글자만 나눠 받는다. 그리기 전에 받지 않으면 다른 글꼴로 그려진다. 못 받으면 기기의 글꼴로 그린다
  const text = JSON.stringify(trip) + '0123456789일자유 시간,Re:There';
  await Promise.allSettled(Object.values(FONT).map((font) => document.fonts.load(font, text)));

  const canvas = document.createElement('canvas');
  const g = canvas.getContext('2d');
  if (!g) throw new Error('그림을 그릴 수 없다');
  const { lines, height } = layout(trip, (line, font) => {
    g.font = font;
    return g.measureText(line).width;
  });

  // 아이폰은 약 1,677만 화소까지만 그린다. 아주 긴 일정은 줄여서 그린다
  const scale = Math.min(1, Math.sqrt(16_777_216 / (WIDTH * height)), 16_384 / height);
  canvas.width = Math.floor(WIDTH * scale);
  canvas.height = Math.floor(height * scale);
  g.scale(scale, scale);
  const background = g.createLinearGradient(0, 0, 0, height);
  background.addColorStop(0, '#e8e1d5');
  background.addColorStop(1, '#f5f0e8');
  g.fillStyle = background;
  g.fillRect(0, 0, WIDTH, height);
  for (const line of lines) {
    g.font = line.font;
    g.fillStyle = line.color;
    g.fillText(line.text, MARGIN, line.y);
  }
  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('그림을 만들지 못했다'))), 'image/png'),
  );
}
