// Claude가 고치면 안 되는 파일을 고치기 직전에 막는다. 까닭은 CLAUDE.md의 "DB"와 docs/16 5장에 있다.
// Edit와 Write만 본다. 터미널 명령으로 고치는 것은 막지 못하고, 받은 데이터는 CI의 ContractFilesTest가 다시 본다
import { spawnSync } from 'node:child_process';
import { basename, dirname, isAbsolute, join } from 'node:path';
import { reason } from './protected.mjs';

const git = (cwd, ...args) => spawnSync('git', ['-C', cwd, ...args], { encoding: 'utf8' });

function check({ tool_input: input, cwd }) {
  if (!input?.file_path) return undefined;
  const file = isAbsolute(input.file_path) ? input.file_path : join(cwd ?? process.cwd(), input.file_path);
  // 아직 없는 폴더에 만드는 파일은 git이 실패한다. 막을 폴더는 모두 이미 있어서 그대로 둔다
  const prefix = git(dirname(file), 'rev-parse', '--show-prefix');
  if (prefix.status !== 0) return undefined;
  const path = prefix.stdout.trim() + basename(file);
  return reason(path, () => git(dirname(file), 'cat-file', '-e', `origin/develop:${path}`).status === 0);
}

let text = '';
for await (const part of process.stdin) text += part;
const why = check(JSON.parse(text));
if (why) {
  console.error(`막았다: ${why} 꼭 바꿔야 하면 사용자에게 까닭을 말하고 직접 해 달라고 한다. 다른 방법으로 돌아가지 않는다.`);
  process.exit(2);
}
