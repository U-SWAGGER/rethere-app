// GitHub에서 사람이 할 일이 생겼을 때만 Slack에 한글로 알린다. 할 일이 없는 소식(CI 성공, 커밋, 합쳐짐, 닫힘)은 보내지 않는다.
// 사람을 부르는 데 쓰는 이름과 Slack 번호는 저장소 비밀값 SLACK_MEMBERS에 있다: {"깃허브아이디": {"name": "승빈", "id": "U0…"}}
import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

const REQUIRED = ['backend test', 'frontend build']; // 합치는 데 꼭 필요한 검사 (docs/16 2장)
const WORKFLOWS = { CI: '시험과 빌드', Smoke: '배포 확인' };

// 제목과 댓글은 누구나 적을 수 있다. 그대로 넣으면 <!channel>로 모두를 부를 수 있다
const esc = (text) => String(text ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

const oneLine = (text, max = 120) => {
  const line = String(text ?? '')
    .replace(/<!--[\s\S]*?-->|!\[[^\]]*\]\([^)]*\)|<img[^>]*>/g, '')
    .replace(/\s+/g, ' ')
    .trim();
  return line.length > max ? `${line.slice(0, max)}…` : line;
};

/**
 * 보낼 글. 보낼 것이 없으면 null이다.
 * @param api GitHub API를 읽는 함수. 실패하면 그 줄만 빼고 보낸다
 */
export async function build(event, p, { members, api }) {
  const name = (login) => members[login]?.name ?? login;
  const call = (logins) => [...new Set(logins)].filter((l) => members[l]).map((l) => `<@${members[l].id}>`).join(' ');
  // "[Feat] #29 초대 링크와 수락"에서 앞의 표시는 뺀다. 번호는 PR 번호와 헷갈린다
  const link = (item) => `<${item.html_url}|#${item.number} ${esc(oneLine(item.title.replace(/^\s*\[[^\]]*\]\s*(#\d+\s*)*/, '') || item.title))}>`;
  const quote = (text) => (oneLine(text) ? `\n> ${esc(oneLine(text))}` : '');
  const read = (path) => api(path).catch(() => null);
  const by = p.sender?.login;

  if (event === 'workflow_run') {
    const run = p.workflow_run;
    if (run.event !== 'push' || !['failure', 'timed_out'].includes(run.conclusion)) return null;
    const last = oneLine(run.head_commit?.message.split('\n')[0]);
    return `🚨 *${esc(run.head_branch)}이 깨졌어요. 이것부터 고쳐요*\n<${run.html_url}|${WORKFLOWS[run.name] ?? esc(run.name)} 실패> · 마지막에 합친 것: ${esc(last)}\n${call([run.actor.login]) || call(Object.keys(members))}`;
  }
  if (p.sender?.type === 'Bot') return null;

  if (event === 'pull_request') {
    const pr = p.pull_request;
    if (pr.draft) return null;
    if (p.action === 'review_requested') {
      const to = call([p.requested_reviewer?.login]);
      return to ? `🙏 *리뷰를 부탁받았어요*\n${link(pr)} (${esc(name(pr.user.login))})\n${to}` : null;
    }
    const files = (await read(`pulls/${pr.number}/files?per_page=100`)) ?? [];
    const sql = files.filter((f) => f.status === 'added').map((f) => f.filename.match(/db\/migration\/(V\d+)__/)?.[1]).filter(Boolean);
    return `👀 *승인이 필요해요*\n${link(pr)} (${esc(name(pr.user.login))})${
      sql.length ? `\nDB 파일이 있어요: ${sql.join(', ')}. 합치기 전에 팀에 알려 주세요` : ''
    }\n${call(Object.keys(members).filter((l) => l !== pr.user.login))}`;
  }

  if (event === 'pull_request_review') {
    const { review, pull_request: pr } = p;
    const author = pr.user.login;
    if (by === author || pr.state !== 'open') return null;
    const to = call([author]);
    if (review.state === 'changes_requested') return `✏️ *고쳐 달라는 리뷰가 왔어요*\n${link(pr)} (${esc(name(by))})${quote(review.body)}\n${to}`;
    if (review.state === 'commented') return `💬 *리뷰에 의견이 달렸어요*\n${link(pr)} (${esc(name(by))})${quote(review.body)}\n${to}`;
    if (review.state !== 'approved') return null;
    const checks = ((await read(`commits/${pr.head.sha}/check-runs?per_page=100`))?.check_runs ?? []).filter((c) => REQUIRED.includes(c.name));
    const next = pr.draft
      ? 'Draft를 풀면 합칠 수 있어요'
      : checks.some((c) => c.status === 'completed' && c.conclusion !== 'success')
        ? 'CI가 실패했으니 먼저 고쳐 주세요'
        : REQUIRED.every((n) => checks.some((c) => c.name === n && c.conclusion === 'success'))
          ? '이제 합칠 수 있어요'
          : 'CI가 통과하면 합칠 수 있어요';
    return `✅ *승인됐어요. ${next}*\n${link(pr)} (${esc(name(by))})${quote(review.body)}\n${to}`;
  }

  if (event === 'issue_comment') {
    const mentioned = [...p.comment.body.matchAll(/@([\w-]+)/g)].map((m) => m[1]);
    // 이슈는 한 사람이 몰아서 만들었다. 담당자가 있으면 만든 사람은 부르지 않는다
    const owners = p.issue.assignees.length ? p.issue.assignees : [p.issue.user];
    const to = call([...owners.map((o) => o.login), ...mentioned].filter((l) => l !== by));
    return to ? `💬 *댓글이 달렸어요*\n${link({ ...p.issue, html_url: p.comment.html_url })} (${esc(name(by))})${quote(p.comment.body)}\n${to}` : null;
  }

  if (event === 'issues' && p.assignee.login !== by) {
    const to = call([p.assignee.login]);
    return to ? `📌 *맡은 일이 생겼어요*\n${link(p.issue)} (${esc(name(by))} 님이 맡겼어요)\n${to}` : null;
  }
  return null;
}

async function main() {
  const { SLACK_WEBHOOK_URL, SLACK_MEMBERS, GH_TOKEN, GITHUB_REPOSITORY, GITHUB_API_URL, GITHUB_EVENT_NAME, GITHUB_EVENT_PATH } = process.env;
  if (!SLACK_WEBHOOK_URL) return console.log('SLACK_WEBHOOK_URL이 없어서 보내지 않는다');
  const api = async (path) => {
    const res = await fetch(`${GITHUB_API_URL}/repos/${GITHUB_REPOSITORY}/${path}`, { headers: { Authorization: `Bearer ${GH_TOKEN}` } });
    if (!res.ok) throw new Error(`GitHub API ${res.status}`);
    return res.json();
  };
  const text = await build(GITHUB_EVENT_NAME, JSON.parse(readFileSync(GITHUB_EVENT_PATH, 'utf8')), { members: JSON.parse(SLACK_MEMBERS || '{}'), api });
  if (!text) return console.log('사람이 할 일이 없어서 보내지 않는다');
  const res = await fetch(SLACK_WEBHOOK_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ text, unfurl_links: false, unfurl_media: false }),
  });
  // 주소는 적지 않는다. 기록이 공개된다
  if (!res.ok) throw new Error(`Slack이 받지 않았다: ${res.status}`);
  console.log('보냈다');
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) await main();
