// 실행: node --test .github/notify/notify.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { build, payload } from './notify.mjs';

const members = Object.fromEntries(['a', 'b', 'c'].map((l) => [l, { name: `이름${l}`, id: `U${l}` }]));
const user = (login, type = 'User') => ({ login, type });
const at = '2026-12-27T11:56:32Z';
const repository = { name: 'rethere-app' };
const pr = (more = {}) => ({ number: 7, title: '[Feat] #29 초대 링크', html_url: 'https://github.test/7', user: user('a'), draft: false, state: 'open', head: { sha: 's' }, assignees: [], requested_reviewers: [], created_at: at, updated_at: at, ...more });
const send = (event, data, answers = {}) =>
  build(event, { repository, ...data }, { members, api: async (path) => Object.entries(answers).find(([k]) => path.startsWith(k))?.[1] ?? Promise.reject(new Error('404')) }).then((m) => m && payload(m).text);
const checks = (...list) => ({ 'commits/s/check-runs': { check_runs: list.map(([name, conclusion]) => ({ name, conclusion, status: conclusion ? 'completed' : 'in_progress' })) } });
const review = (state, more = {}, login = 'b') => ({ sender: user(login), review: { state, body: null, submitted_at: at }, pull_request: pr(more) });

test('새 PR은 작성자를 뺀 모두를 부르고 DB 파일을 알린다', async () => {
  const files = { 'pulls/7/files': [{ filename: 'backend/src/main/resources/db/migration/V19__x.sql', status: 'added' }, { filename: 'a.ts', status: 'added' }] };
  const text = await send('pull_request', { action: 'opened', sender: user('a'), pull_request: pr() }, files);
  assert.equal(text, '👀 *승인이 필요해요*\n<https://github.test/7|#7 초대 링크>\nDB 파일이 있어요: V19. 합치기 전에 팀에 알려 주세요\n*할 사람* <@Ub> <@Uc>\n*할 일* 코드를 보고 승인해 주세요\n*저장소* rethere-app · *요청한 사람* 이름a · *작업자* 이름a · *담당자* 이름a · *리뷰어* 아직 없음 · *시각* 12월 27일 (일) 20:56');
  // 파일을 읽지 못해도 알림은 간다
  assert.match(await send('pull_request', { action: 'opened', sender: user('a'), pull_request: pr() }), /승인이 필요해요/);
});

test('Draft와 봇이 한 일은 보내지 않는다', async () => {
  assert.equal(await send('pull_request', { action: 'opened', sender: user('a'), pull_request: pr({ draft: true }) }), null);
  assert.equal(await send('pull_request', { action: 'opened', sender: user('x', 'Bot'), pull_request: pr() }), null);
});

test('승인은 작성자만 부르고 CI에 따라 다음 할 일이 다르다', async () => {
  const ok = await send('pull_request_review', review('approved'), checks(['backend test', 'success'], ['frontend build', 'success']));
  assert.match(ok, /\*할 사람\* <@Ua>\n\*할 일\* 이제 합칠 수 있어요\n.*\*리뷰한 사람\* 이름b · .*\*리뷰어\* 이름b · /);
  assert.match(await send('pull_request_review', review('approved'), checks(['backend test', null], ['frontend build', 'success'])), /CI가 통과하면/);
  assert.match(await send('pull_request_review', review('approved'), checks(['backend test', 'failure'])), /먼저 고쳐 주세요/);
  assert.match(await send('pull_request_review', review('approved', { draft: true })), /Draft를 풀면/);
  // 검사를 읽지 못하면 합칠 수 있다고 말하지 않는다
  assert.match(await send('pull_request_review', review('approved')), /CI가 통과하면/);
});

test('자기 PR에 남긴 의견과 끝난 PR의 리뷰는 보내지 않는다', async () => {
  assert.equal(await send('pull_request_review', review('commented', {}, 'a')), null);
  assert.equal(await send('pull_request_review', review('approved', { state: 'closed' })), null);
  assert.match(await send('pull_request_review', review('changes_requested')), /고쳐 달라는/);
});

test('댓글은 쓴 사람을 빼고 담당자와 언급된 사람을 부르고, 담당자가 없으면 만든 사람을 부른다', async () => {
  const comment = (body, by) => ({ sender: user(by), comment: { body, html_url: 'https://github.test/c', created_at: at }, issue: { ...pr(), assignees: [user('a')] } });
  assert.match(await send('issue_comment', comment('@c 봐 주세요', 'b')), /\*할 사람\* <@Ua> <@Uc>\n/);
  assert.equal(await send('issue_comment', comment('혼잣말', 'a')), null);
  const issue = (assignees) => ({ ...comment('질문', 'b'), issue: { ...pr(), assignees } });
  assert.match(await send('issue_comment', issue([user('c')])), /\*할 사람\* <@Uc>\n/);
  assert.match(await send('issue_comment', issue([])), /\*할 사람\* <@Ua>\n/);
});

test('제목과 댓글로 모두를 부르거나 링크를 끼워 넣을 수 없다', async () => {
  const text = await send('issue_comment', { sender: user('b'), comment: { body: '<!channel> <https://evil.test|여기>', html_url: 'https://github.test/c', created_at: at }, issue: { ...pr({ title: '<!here> 제목' }), assignees: [] } });
  assert.ok(!text.includes('<!') && !text.includes('<https://evil'));
});

test('develop이 실패했을 때만 알리고 성공은 보내지 않는다', async () => {
  const run = (conclusion, event = 'push') => ({ workflow_run: { name: 'CI', event, conclusion, head_branch: 'develop', html_url: 'https://github.test/r', updated_at: at, actor: user('c'), head_commit: { message: 'feat: 가 (#1)\n\n본문' } } });
  assert.equal(await send('workflow_run', run('success')), null);
  assert.equal(await send('workflow_run', run('failure', 'pull_request')), null);
  assert.equal(await send('workflow_run', run('failure')), '🚨 *develop이 깨졌어요*\n<https://github.test/r|시험과 빌드 실패>\n마지막에 합친 것: feat: 가 (#1)\n*할 사람* <@Uc>\n*할 일* 다른 일보다 이것부터 고쳐 주세요\n*저장소* rethere-app · *마지막에 합친 사람* 이름c · *시각* 12월 27일 (일) 20:56');
});

test('이슈는 남이 맡겼을 때만 알린다', async () => {
  assert.match(await send('issues', { action: 'assigned', sender: user('a'), assignee: user('b'), issue: pr() }), /맡은 일이 생겼어요[\s\S]*\*할 사람\* <@Ub>\n[\s\S]*\*맡긴 사람\* 이름a/);
  assert.equal(await send('issues', { action: 'assigned', sender: user('b'), assignee: user('b'), issue: pr() }), null);
});

test('요청한 사람, 작업자, 담당자, 리뷰어가 달라도 섞이지 않는다', async () => {
  const pull_request = pr({ assignees: [user('b')], requested_reviewers: [user('c')] });
  const text = await send('pull_request', { action: 'review_requested', sender: user('b'), requested_reviewer: user('c'), pull_request });
  assert.match(text, /\*할 사람\* <@Uc>\n[\s\S]*\*요청한 사람\* 이름b · \*작업자\* 이름a · \*담당자\* 이름b · \*리뷰어\* 이름c · /);
});

test('표는 첫 줄이 이름, 둘째 줄이 값이고 빈칸이 없다', () => {
  const [, , table] = payload({ text: '글', table: [['작업자', '이름a'], ['리뷰어', '아직 없음']] }).blocks;
  assert.deepEqual(table.rows.map((row) => row.map((cell) => cell.text)), [['작업자', '리뷰어'], ['이름a', '아직 없음']]);
});
