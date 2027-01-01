import { posix } from 'node:path';

// docs/23의 구조 가운데 Steiger(npm run fsd)가 보지 못하는 것을 본다. test/structure.test.ts가 쓴다.
// Steiger는 레이어 안의 import 방향만 보고, 레이어 밖의 파일은 보지 않는다

/** 새 구조로 옮긴 파일. 옛 화면은 old-pages에 있고, pages에는 폴더만 둔다 */
const MOVED = /^(app|widgets|features|entities|shared|pages\/[^/]+)\//;
/** 밖에서 가져와도 되는 파일. app과 shared는 슬라이스 없이 바로 나눈다. pages/trip은 여행 화면의 묶음이라 한 단계 더 들어간다 */
const DOOR = /^((app|pages|widgets|features|entities|shared)\/[^/]+|pages\/trip\/[^/]+)\/index\.tsx?$/;
const CODE = /\.(tsx?|css)$/;
const IMAGE = /\.(png|jpe?g|webp|svg|gif|avif)$/;

/** 브라우저의 기능을 바로 써도 되는 파일. 앞은 옮기기 전, 뒤는 옮긴 뒤의 자리다. 더하려면 PR에 까닭을 적는다 */
const BROWSER: [string, RegExp, RegExp][] = [
  ['fetch', /\bfetch\s*\(/, /^shared\/api\/.+$/],
  ['EventSource', /\bEventSource\b/, /^(useTripEvents\.ts|pages\/trip\/plan\/model\/.+)$/],
  [
    '브라우저 저장소',
    /\b(local|session)Storage\b/,
    /^(entities\/user\/.+|features\/show-map\/.+|pages\/request\/.+)$/,
  ],
];

/** 한 줄에 하나인 목록을 읽는다. 첫 칸이 경로이고, 뒤에는 까닭이나 출처를 적는다 */
export const readList = (text: string) =>
  text
    .split(/\r?\n/)
    .filter((line) => line.trim() && !line.startsWith('#'))
    .map((line) => line.trim().split(/\s+/)[0]);

/** 주석 줄을 뺀다. 주석에 적은 fetch()까지 걸리지 않게 한다 */
const withoutComments = (text: string) => text.replace(/^\s*(\/\/|\/?\*).*$/gm, '');

/** 가져오는 파일들. src 아래의 경로로 바꾼다. 라이브러리와 없는 파일은 뺀다 */
function imports(path: string, text: string, files: Map<string, string>) {
  const pattern = path.endsWith('.css')
    ? /@import\s+(?:url\(\s*)?(['"])([^'"]+)\1/g
    : /\b(?:from|import)\s*\(?\s*(['"`])((?:\.|@\/)[^'"`$]*)\1/g;
  return [...text.matchAll(pattern)].flatMap(([, , from]) => {
    const to = from.startsWith('@/') ? from.slice(2) : posix.join(posix.dirname(path), from);
    return ['', '.ts', '.tsx', '/index.ts', '/index.tsx'].map((end) => to + end).filter((f) => files.has(f)).slice(0, 1);
  });
}

/**
 * 구조에 어긋나는 것. 없으면 빈 목록이다
 *
 * @param files src 아래의 경로와 내용. 그림의 내용은 비워도 된다
 * @param legacy 아직 옮기지 않은 파일 (tools/legacy-files.txt)
 * @param images 출처를 적은 그림 (tools/images.txt)
 */
export function problems(files: Map<string, string>, legacy: string[], images: string[]) {
  const found: string[] = [];
  const say = (path: string, why: string) => found.push(`${path}: ${why}`);

  for (const path of legacy) {
    if (!files.has(path)) say(path, '없는 파일이 목록에 있다. tools/legacy-files.txt에서 지운다');
    else if (MOVED.test(path)) say(path, '옮긴 파일이다. tools/legacy-files.txt에서 지운다');
  }
  for (const path of images) if (!files.has(path)) say(path, '없는 그림이 목록에 있다. tools/images.txt에서 지운다');

  for (const [path, raw] of files) {
    if (IMAGE.test(path)) {
      if (!images.includes(path)) say(path, '출처를 모르는 그림이다. tools/images.txt에 출처와 라이선스를 적는다');
      continue;
    }
    if (!CODE.test(path)) {
      say(path, 'src에는 ts, tsx, css와 그림만 둔다. 데모의 jsx는 그대로 넣지 않는다');
      continue;
    }
    const moved = MOVED.test(path);
    const text = withoutComments(raw);
    if (!moved && !legacy.includes(path)) say(path, '새 파일은 새 구조에 만든다 (docs/23 3장)');

    for (const to of imports(path, text, files)) {
      if (moved && !MOVED.test(to)) say(path, `아직 옮기지 않은 ${to}를 가져온다. 아래 레이어부터 옮긴다`);
      if (!moved && MOVED.test(to) && !DOOR.test(to)) say(path, `${to}를 바로 가져온다. index.ts로 가져온다`);
    }
    if (path.endsWith('.css')) {
      if (moved && !path.startsWith('app/styles/') && /:[^;{}]*(#[\da-f]{3,8}\b|\b(rgb|hsl)a?\()/i.test(text))
        say(path, '색을 직접 적었다. app/styles의 변수를 쓴다');
      continue;
    }
    for (const [name, used, allowed] of BROWSER)
      if (used.test(text) && !allowed.test(path)) say(path, `${name}를 바로 쓴다. 정해 둔 파일에서만 쓴다 (tools/structure.ts)`);
    if (!moved) continue;
    if (/\bexport\s*\*/.test(text)) say(path, 'export *를 쓴다. 밖에서 쓸 것만 이름으로 내보낸다');
    if (/\bimport\s*\(\s*([^'"`\s]|`[^`]*\$\{)/.test(text)) say(path, 'import()에는 따옴표로 적은 경로만 쓴다. 다른 모양은 검사하지 못한다');
    if (/\bcss`/.test(text)) say(path, '데모의 css 글을 옮겼다. CSS Modules로 바꾼다');
  }
  return found;
}
