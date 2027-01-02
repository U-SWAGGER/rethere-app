import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';
import { reason } from './protected.mjs';

const DB = 'backend/src/main/resources/db/migration/';
const yes = () => true;
const no = () => false;

test('받은 데이터는 막고 설명은 고칠 수 있다', () => {
  assert.ok(reason('contracts/public_view.json', no));
  assert.ok(reason('contracts/data.lock.json', no));
  assert.ok(reason(`${DB}V13__seed.sql`, no));
  assert.ok(reason(`${DB}V99__seed_changes.sql`, no));
  assert.equal(reason('contracts/README.md', yes), undefined);
});

test('합친 V 파일만 막는다', () => {
  assert.ok(reason(`${DB}V4__users.sql`, yes));
  assert.equal(reason(`${DB}V99__new_table.sql`, no), undefined);
});

test('다른 파일은 막지 않는다', () => {
  assert.equal(reason('frontend/src/api.ts', yes), undefined);
  assert.equal(reason('backend/latest-migration.txt', yes), undefined);
  assert.equal(reason('docs/contracts/a.md', yes), undefined);
});

test('훅으로 부르면 막을 때만 2로 끝난다', () => {
  const root = fileURLToPath(new URL('../../', import.meta.url));
  const run = (path) =>
    spawnSync(process.execPath, [fileURLToPath(new URL('protect-files.mjs', import.meta.url))], {
      input: JSON.stringify({ cwd: root, tool_name: 'Edit', tool_input: { file_path: path } }),
      encoding: 'utf8',
    });
  const blocked = run(`${root}contracts/public_view.json`);
  assert.equal(blocked.status, 2);
  assert.match(blocked.stderr, /막았다/);
  assert.equal(run('contracts/public_view.json').status, 2);
  assert.equal(run('README.md').status, 0);
  assert.equal(run('no-such-folder/a.md').status, 0);
});
