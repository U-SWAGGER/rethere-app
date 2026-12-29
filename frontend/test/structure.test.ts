import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { posix } from 'node:path';
import { test } from 'node:test';

// docs/21의 구조를 지키는지 본다. import의 방향은 npm run fsd가 보고, 여기서는 그것이 보지 못하는 레이어 밖의 파일을 본다

/** 다 옮긴 PR에서 true로 바꾼다. 그 뒤로는 레이어 밖에 파일을 만들 수 없다 */
const ALL_MOVED = false;

const MOVED = /^(app|widgets|features|entities|shared|pages\/[^/]+)\//;

/** 옮긴 파일이 가져오는 것 가운데 아직 옮기지 않은 것. files는 src 아래의 경로와 내용이다 */
function importsOfUnmoved(files: Map<string, string>) {
  const known = [...files.keys()];
  const found: string[] = [];
  for (const [path, text] of files) {
    if (!MOVED.test(path)) continue;
    for (const [, from] of text.matchAll(/(?:from|import)\s*\(?\s*['"]((?:\.|@\/)[^'"]*)['"]/g)) {
      const to = from.startsWith('@/') ? from.slice(2) : posix.join(posix.dirname(path), from);
      const file = known.find((k) => k === to || k.replace(/\.tsx?$/, '') === to);
      if (file && !MOVED.test(file)) found.push(`${path} → ${file}`);
    }
  }
  return found;
}

const src = new URL('../src/', import.meta.url);
const files = new Map(
  readdirSync(src, { recursive: true, encoding: 'utf8' })
    .map((path) => path.replaceAll('\\', '/'))
    .filter((path) => /\.tsx?$/.test(path))
    .map((path) => [path, readFileSync(new URL(path, src), 'utf8')]),
);

test('옮긴 파일은 아직 옮기지 않은 파일을 가져오지 않는다. 아래 레이어부터 옮긴다', () => {
  assert.ok(files.size > 100);
  assert.deepEqual(importsOfUnmoved(files), []);
});

test('다 옮긴 뒤에는 레이어 밖에 파일이 없다', { skip: !ALL_MOVED }, () => {
  assert.deepEqual([...files.keys()].filter((path) => !MOVED.test(path)), []);
});

test('상대 경로와 @/로 가져온 것을 모두 찾는다', () => {
  const sample = new Map([
    ['dates.ts', ''],
    ['components/Old.tsx', "import '../dates';"],
    ['shared/lib/ok.ts', ''],
    ['entities/place/ui/Card.tsx', "import { a } from '../../../dates';\nimport ok from '@/shared/lib/ok';"],
    ['pages/home/ui/Home.tsx', "const Old = lazy(() => import('@/components/Old'));"],
    ['pages/Flat.tsx', "import Old from '../components/Old';"],
  ]);
  assert.deepEqual(importsOfUnmoved(sample), [
    'entities/place/ui/Card.tsx → dates.ts',
    'pages/home/ui/Home.tsx → components/Old.tsx',
  ]);
});
