import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { after, test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { problems, readList } from '../tools/structure.ts';

// docs/23의 구조를 지키는지 본다. 아래의 어긋난 예시는 검사가 정말 잡는지 보는 것이라 지우지 않는다

const root = fileURLToPath(new URL('../', import.meta.url));
const read = (path: string) => readFileSync(join(root, path), 'utf8');

test('지금 코드가 구조를 지킨다', () => {
  const files = new Map(
    readdirSync(join(root, 'src'), { recursive: true, withFileTypes: true })
      .filter((f) => f.isFile())
      .map((f) => join(f.parentPath, f.name).slice(join(root, 'src/').length).replaceAll('\\', '/'))
      .map((path) => [path, /\.(tsx?|css)$/.test(path) ? read(`src/${path}`) : '']),
  );
  assert.ok(files.size > 100);
  assert.deepEqual(problems(files, readList(read('tools/legacy-files.txt')), readList(read('tools/images.txt'))), []);
});

/** 규칙을 모두 지킨 작은 코드. 어긋난 예시는 여기에 하나씩 더한다 */
const GOOD = {
  'dates.ts': 'export const day = 1;',
  'styles/site.css': '.a { color: #fff }',
  'components/Old.tsx': "import { day } from '../dates';\nimport { Card } from '@/entities/place';\nexport default Card(day);",
  'shared/api/index.ts': "export { api } from './client';",
  'shared/api/client.ts': "export const api = (path: string) => fetch(path);",
  'entities/place/index.ts': "export { Card } from './ui/Card';",
  'entities/place/ui/Card.tsx': "import { api } from '@/shared/api';\nimport css from './Card.module.css';\n// fetch()는 쓰지 않는다\nexport const Card = (n: number) => [n, api, css];",
  'entities/place/ui/Card.module.css': '.card { color: var(--ink) }',
  'features/save/index.ts': "export { save } from './model/save';",
  'features/save/model/save.ts': 'export const save = 1;',
  'pages/works/index.ts': "export { Works } from './ui/Works';",
  'pages/works/ui/Works.tsx': "import { Card } from '@/entities/place';\nimport { save } from '@/features/save';\nexport const Works = [Card, save, () => import('./Lazy')];",
  'pages/works/ui/Lazy.tsx': 'export default 1;',
  'app/styles/tokens.css': ':root { --ink: #241f1a }',
  'assets/pin.webp': '',
};
const LEGACY = ['dates.ts', 'styles/site.css', 'components/Old.tsx'];
const check = (more: Record<string, string> = {}, legacy = LEGACY) =>
  problems(new Map(Object.entries({ ...GOOD, ...more })), legacy, ['assets/pin.webp']);

test('지킨 예시는 통과한다', () => assert.deepEqual(check(), []));

/** 여행 화면의 묶음. pages/trip에는 index.ts를 두지 않고, 그 아래의 폴더 하나가 슬라이스 하나다 */
const TRIP = {
  'pages/trip/plan/index.ts': "export { Trip } from './ui/Trip';",
  'pages/trip/plan/ui/Trip.tsx': "import { events } from '../model/events';\nexport const Trip = events;",
  'pages/trip/plan/model/events.ts': "export const events = () => new EventSource('/api');",
  'pages/trip/form/index.ts': "export { TripForm } from './ui/TripForm';",
  'pages/trip/form/ui/TripForm.tsx': 'export const TripForm = 1;',
};

test('묶음 안의 화면도 index.ts로 가져온다', () =>
  assert.deepEqual(check({ ...TRIP, 'components/Old.tsx': "import { Trip } from '@/pages/trip/plan';\nexport default Trip;" }), []));

const BAD: [string, Record<string, string>, RegExp][] = [
  ['옛 폴더에 새 컴포넌트', { 'components/New.tsx': '' }, /^components\/New\.tsx: 새 파일은/],
  ['옛 폴더에 새 화면', { 'pages/New.tsx': '' }, /^pages\/New\.tsx: 새 파일은/],
  ['레이어가 아닌 새 폴더', { 'hooks/useX.ts': '' }, /^hooks\/useX\.ts: 새 파일은/],
  ['데모의 jsx', { 'pages/works/ui/Web.jsx': '' }, /Web\.jsx: src에는/],
  ['데모의 css 글', { 'pages/works/ui/Lazy.tsx': 'export default css`color: red`;' }, /데모의 css 글/],
  ['옮긴 파일이 옛 파일을 가져옴', { 'pages/works/ui/Lazy.tsx': "import '../../../dates';" }, /옮기지 않은 dates\.ts/],
  ['옮긴 파일이 @/로 옛 파일을 가져옴', { 'pages/works/ui/Lazy.tsx': "import { day } from '@/dates';" }, /옮기지 않은 dates\.ts/],
  ['옮긴 파일이 옛 CSS를 가져옴', { 'pages/works/ui/Lazy.tsx': "import '../../../styles/site.css';" }, /옮기지 않은 styles\/site\.css/],
  ['백틱으로 옛 파일을 가져옴', { 'pages/works/ui/Lazy.tsx': 'export default import(`../../../dates.ts`);' }, /옮기지 않은 dates\.ts/],
  ['변수로 가져옴', { 'pages/works/ui/Lazy.tsx': 'export default (p: string) => import(p);' }, /따옴표로 적은 경로만/],
  ['옛 파일이 슬라이스의 안쪽을 가져옴', { 'components/Old.tsx': "import '@/entities/place/ui/Card';" }, /index\.ts로 가져온다/],
  ['옛 파일이 묶음 안 화면의 안쪽을 가져옴', { ...TRIP, 'components/Old.tsx': "import '@/pages/trip/plan/ui/Trip';" }, /index\.ts로 가져온다/],
  ['여행 일정이 아닌 여행 화면에서 EventSource', { ...TRIP, 'pages/trip/form/model/x.ts': "export default new EventSource('/api');" }, /EventSource를 바로 쓴다/],
  ['화면에서 fetch', { 'pages/works/ui/Lazy.tsx': "export default fetch('/api/works');" }, /fetch를 바로 쓴다/],
  ['화면에서 localStorage', { 'pages/works/ui/Lazy.tsx': "export default localStorage.getItem('a');" }, /브라우저 저장소를 바로 쓴다/],
  ['화면에서 EventSource', { 'pages/works/ui/Lazy.tsx': "export default new EventSource('/api');" }, /EventSource를 바로 쓴다/],
  ['옛 파일에서 새로 fetch', { 'components/Old.tsx': "export default fetch('/api/works');" }, /^components\/Old\.tsx: fetch를/],
  ['모두 내보내기', { 'entities/place/index.ts': "export * from './ui/Card';" }, /export \*를 쓴다/],
  ['색을 직접 적음', { 'entities/place/ui/Card.module.css': '.card { border: 1px solid #d8cabb }' }, /색을 직접 적었다/],
  ['출처를 모르는 그림', { 'assets/poster.jpg': '' }, /출처를 모르는 그림/],
];
for (const [name, more, expected] of BAD)
  test(`잡는다: ${name}`, () => {
    const found = check(more);
    assert.equal(found.length, 1, found.join('\n'));
    assert.match(found[0], expected);
  });

test('목록은 줄기만 한다. 없어졌거나 옮긴 파일이 남으면 잡는다', () => {
  assert.match(check({}, [...LEGACY, 'components/Gone.tsx'])[0], /없는 파일이 목록에 있다/);
  assert.match(check({}, [...LEGACY, 'features/save/index.ts'])[0], /옮긴 파일이다/);
});

// Steiger도 정말 잡는지 본다. 설정을 끄거나 버전을 올렸을 때 조용히 통과하는 것을 막는다
// node_modules 아래의 파일은 Steiger가 보지 않아서 임시 폴더에 만든다
const temp = mkdtempSync(join(tmpdir(), 'rethere-structure-'));
after(() => rmSync(temp, { recursive: true, force: true }));

function steiger(name: string, files: Record<string, string>) {
  const dir = join(temp, name);
  for (const [path, text] of Object.entries(files)) {
    mkdirSync(dirname(join(dir, 'src', path)), { recursive: true });
    writeFileSync(join(dir, 'src', path), text);
  }
  writeFileSync(join(dir, 'tsconfig.json'), '{ "compilerOptions": { "module": "ESNext", "moduleResolution": "bundler", "paths": { "@/*": ["./src/*"] } } }');
  const bin = join(root, 'node_modules/steiger', JSON.parse(read('node_modules/steiger/package.json')).bin.steiger);
  const run = spawnSync(process.execPath, [bin, './src', '--reporter', 'json', '--config', join(root, 'steiger.config.mjs')], { cwd: dir, encoding: 'utf8' });
  assert.ok(run.stdout.trim().startsWith('['), run.stderr || run.stdout);
  return { status: run.status, rules: (JSON.parse(run.stdout) as { ruleName: string }[]).map((d) => d.ruleName) };
}

test('Steiger는 지킨 예시를 통과시킨다', () => assert.deepEqual(steiger('good', GOOD), { status: 0, rules: [] }));

/** pages에 바로 둔 폴더가 모두 n개가 되게 더한다. GOOD에 works가 있다 */
const pages = (n: number) =>
  Object.fromEntries(
    Array.from({ length: n - 1 }, (_, i) => [
      [`pages/screen-${i}/index.ts`, "export { A } from './ui/A';"],
      [`pages/screen-${i}/ui/A.tsx`, 'export const A = 1;'],
    ]).flat(),
  );

test('Steiger는 묶음 안의 화면을 pages의 20개에 세지 않는다', () =>
  assert.deepEqual(steiger('group', { ...GOOD, ...pages(20), ...TRIP }), { status: 0, rules: [] }));

for (const [name, files, rule] of [
  ['up', { 'entities/place/ui/Card.tsx': "import { save } from '@/features/save';\nexport const Card = save;" }, 'fsd/forbidden-imports'],
  ['across', { 'features/other/index.ts': "export { a } from './model/a';", 'features/other/model/a.ts': "import { save } from '@/features/save';\nexport const a = save;" }, 'fsd/forbidden-imports'],
  ['inside', { 'pages/works/ui/Lazy.tsx': "import { Card } from '@/entities/place/ui/Card';\nexport default Card;" }, 'fsd/no-public-api-sidestep'],
  ['inside-relative', { 'pages/works/ui/Lazy.tsx': "import { Card } from '../../../entities/place/ui/Card';\nexport default Card;" }, 'fsd/no-public-api-sidestep'],
  ['many', pages(21), 'fsd/excessive-slicing'],
  ['across-in-group', { ...TRIP, 'pages/trip/form/ui/TripForm.tsx': "import { Trip } from '@/pages/trip/plan';\nexport const TripForm = Trip;" }, 'fsd/forbidden-imports'],
  ['index-in-group', { ...TRIP, 'pages/trip/index.ts': "export { Trip } from './plan';" }, 'fsd/no-segmentless-slices'],
  ['no-index', { 'entities/work/ui/Row.tsx': 'export const Row = 1;' }, 'fsd/public-api'],
] as [string, Record<string, string>, string][])
  test(`Steiger가 잡는다: ${name}`, () => {
    const { status, rules } = steiger(name, { ...GOOD, ...files });
    assert.notEqual(status, 0);
    assert.ok(rules.includes(rule), rules.join(', '));
  });
