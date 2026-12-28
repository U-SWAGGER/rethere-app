// GitHub에서 사람이 할 일이 생겼을 때만 Slack에 한글로 알린다. 할 일이 없는 소식(CI 성공, 커밋, 합쳐짐, 닫힘)은 보내지 않는다.
// 사람을 부르는 데 쓰는 이름과 Slack 번호는 저장소 비밀값 SLACK_MEMBERS에 있다: {"깃허브아이디": {"name": "승빈", "id": "U0…"}}
import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

// 합치는 데 꼭 필요한 검사 (docs/16 2장). rethere-dataset도 이 파일을 받아 쓰고, 검사 이름은 거기 워크플로에 적는다
const REQUIRED = (process.env.REQUIRED_CHECKS || 'backend test,frontend build').split(',');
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

// "[Feat] #29 초대 링크와 수락"에서 앞의 표시는 뺀다. 번호는 PR 번호와 헷갈린다
const shortTitle = (title, max) => oneLine(title.replace(/^\s*\[[^\]]*\]\s*(#\d+\s*)*/, '') || title, max);

// 알림이 쌓여도 언제 일인지 알 수 있게 날짜까지 적는다. 실행하는 컴퓨터는 UTC다
const when = (iso) =>
  new Intl.DateTimeFormat('ko-KR', { timeZone: 'Asia/Seoul', month: 'long', day: 'numeric', weekday: 'short', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).format(new Date(iso));

const people = (members) => ({
  name: (login) => members[login]?.name ?? login,
  call: (logins) => [...new Set(logins)].filter((l) => members[l]).map((l) => `<@${members[l].id}>`).join(' '),
});

/**
 * Slack에 보낼 것. rows의 첫 줄은 칸 이름이고, 칸은 글이거나 { text, url }이다.
 * 사람을 부르는 @는 표 위의 글에 둔다. text는 휴대폰 알림에 쓰이고, 표를 쓸 수 없을 때 대신 보낸다
 */
export const payload = ({ text, rows }) => {
  const [head, ...body] = rows;
  const plain = (cell) => (cell.url ? `<${cell.url}|${esc(cell.text)}>` : esc(cell));
  const cell = (c) =>
    c.url ? { type: 'rich_text', elements: [{ type: 'rich_text_section', elements: [{ type: 'link', url: c.url, text: c.text }] }] } : { type: 'raw_text', text: c };
  return {
    text: [text, ...body.map((row) => row.map((c, i) => `*${head[i]}* ${plain(c)}`).join(' · '))].join('\n'),
    // 같은 앱이 잇달아 보내면 Slack이 한 덩어리로 붙인다. 알림마다 위에 선을 긋는다
    blocks: [
      { type: 'divider' },
      { type: 'section', text: { type: 'mrkdwn', text } },
      { type: 'table', rows: rows.map((row) => row.map(cell)), column_settings: head.map(() => ({ is_wrapped: true })) },
    ],
    unfurl_links: false,
    unfurl_media: false,
  };
};

/**
 * 방금 생긴 일의 알림. 보낼 것이 없으면 null이다.
 * @param api GitHub API를 읽는 함수. 실패하면 그 줄만 빼고 보낸다
 */
export async function build(event, p, { members, api }) {
  const { name, call } = people(members);
  const names = (users, none) => [...new Set(users.map((u) => u.login ?? u.name))].map(name).join(', ') || none;
  const link = (item) => `<${item.html_url}|#${item.number} ${esc(shortTitle(item.title))}>`;
  const quote = (text) => (oneLine(text) ? `> ${esc(oneLine(text))}` : '');
  const read = (path) => api(path).catch(() => null);
  const by = p.sender?.login;

  // 모든 알림이 같은 모양이다. 글: 무슨 일, 무엇에 대해, 할 사람, 할 일. 표: 저장소, 누가 한 일인지, 맡은 역할, 시각
  const message = ({ title, about, to, todo, did, who = by, at, roles = [], more = [] }) => ({
    text: [title, about, ...more, `*할 사람* ${to}`, `*할 일* ${todo}`].filter(Boolean).join('\n'),
    rows: [
      ['저장소', did, ...roles.map(([role]) => role), '시각'],
      [p.repository.name, name(who), ...roles.map(([, value]) => value), when(at)],
    ],
  });
  // 담당자는 PR이 올라온 몇 초 뒤에 올린 사람으로 달린다 (assign-author.yml). 아직 비어 있으면 올린 사람을 적는다
  const prRoles = (pr, reviewers = []) => [
    ['작업자', name(pr.user.login)],
    ['담당자', names(pr.assignees?.length ? pr.assignees : [pr.user])],
    ['리뷰어', names([...reviewers, ...(pr.requested_reviewers ?? []), ...(pr.requested_teams ?? [])], '아직 없음')],
  ];

  if (event === 'workflow_run') {
    const run = p.workflow_run;
    if (run.event !== 'push' || !['failure', 'timed_out'].includes(run.conclusion)) return null;
    return message({
      title: `🚨 *${esc(run.head_branch)}이 깨졌어요*`,
      about: `<${run.html_url}|${WORKFLOWS[run.name] ?? esc(run.name)} 실패>`,
      more: [`마지막에 합친 것: ${esc(oneLine(run.head_commit?.message.split('\n')[0]))}`],
      to: call([run.actor.login]) || call(Object.keys(members)),
      todo: '다른 일보다 이것부터 고쳐 주세요',
      did: '마지막에 합친 사람',
      who: run.actor.login,
      at: run.updated_at,
    });
  }
  if (p.sender?.type === 'Bot') return null;

  if (event === 'pull_request') {
    const pr = p.pull_request;
    if (pr.draft) return null;
    const asked = { about: link(pr), did: '요청한 사람', at: p.action === 'opened' ? pr.created_at : pr.updated_at, roles: prRoles(pr, p.requested_reviewer ? [p.requested_reviewer] : []) };
    if (p.action === 'review_requested') {
      if (p.requested_reviewer?.login === by) return null; // 스스로 리뷰어가 된 것은 부탁이 아니다
      const to = call([p.requested_reviewer?.login]);
      // 처음 부탁하는 것은 "승인이 필요해요"로 이미 불렀다. 다시 봐 달라는 것만 보낸다. 봇이 올린 PR은 부른 적이 없다
      const reviews = to && pr.user.type !== 'Bot' ? await read(`pulls/${pr.number}/reviews?per_page=100`) : null;
      if (reviews && !reviews.some((r) => r.user?.login === p.requested_reviewer.login)) return null;
      return to ? message({ ...asked, title: '🙏 *리뷰를 부탁받았어요*', to, todo: '코드를 보고 리뷰를 남겨 주세요' }) : null;
    }
    const files = (await read(`pulls/${pr.number}/files?per_page=100`)) ?? [];
    const sql = files.filter((f) => f.status === 'added').map((f) => f.filename.match(/db\/migration\/(V\d+)__/)?.[1]).filter(Boolean);
    return message({
      ...asked,
      title: '👀 *승인이 필요해요*',
      to: call(Object.keys(members).filter((l) => l !== pr.user.login)),
      todo: '코드를 보고 승인해 주세요',
      more: sql.length ? [`DB 파일이 있어요: ${sql.join(', ')}. 합치기 전에 팀에 알려 주세요`] : [],
    });
  }

  if (event === 'pull_request_review') {
    const { review, pull_request: pr } = p;
    const author = pr.user.login;
    if (by === author || pr.state !== 'open') return null;
    const reviewed = { about: link(pr), to: call([author]), did: '리뷰한 사람', at: review.submitted_at, roles: prRoles(pr, [p.sender]), more: [quote(review.body)] };
    if (review.state === 'changes_requested') return message({ ...reviewed, title: '✏️ *고쳐 달라는 리뷰가 왔어요*', todo: '고친 다음 리뷰를 다시 부탁해 주세요' });
    if (review.state === 'commented') return message({ ...reviewed, title: '💬 *리뷰에 의견이 달렸어요*', todo: '의견을 보고 답하거나 고쳐 주세요' });
    if (review.state !== 'approved') return null;
    const checks = ((await read(`commits/${pr.head.sha}/check-runs?per_page=100`))?.check_runs ?? []).filter((c) => REQUIRED.includes(c.name));
    const todo = pr.draft
      ? 'Draft를 풀면 합칠 수 있어요'
      : checks.some((c) => c.status === 'completed' && c.conclusion !== 'success')
        ? 'CI가 실패했으니 먼저 고쳐 주세요'
        : REQUIRED.every((n) => checks.some((c) => c.name === n && c.conclusion === 'success'))
          ? '이제 합칠 수 있어요'
          : 'CI가 통과하면 합칠 수 있어요';
    return message({ ...reviewed, title: '✅ *승인됐어요*', todo });
  }

  const issueRoles = (issue) => [
    [issue.pull_request ? '작업자' : '이슈 만든 사람', name(issue.user.login)],
    ['담당자', names(issue.assignees, '아직 없음')],
  ];

  if (event === 'issue_comment') {
    const mentioned = [...p.comment.body.matchAll(/@([\w-]+)/g)].map((m) => m[1]);
    // 이슈는 한 사람이 몰아서 만들었다. 담당자가 있으면 만든 사람은 부르지 않는다
    const owners = p.issue.assignees.length ? p.issue.assignees : [p.issue.user];
    const to = call([...owners.map((o) => o.login), ...mentioned].filter((l) => l !== by));
    if (!to) return null;
    return message({
      title: `💬 *${p.issue.pull_request ? 'PR' : '이슈'}에 댓글이 달렸어요*`,
      about: link({ ...p.issue, html_url: p.comment.html_url }),
      more: [quote(p.comment.body)],
      to,
      todo: '댓글을 보고 필요하면 답해 주세요',
      did: '댓글 쓴 사람',
      at: p.comment.created_at,
      roles: issueRoles(p.issue),
    });
  }

  if (event === 'issues' && p.assignee.login !== by) {
    const to = call([p.assignee.login]);
    if (!to) return null;
    return message({ title: '📌 *맡은 일이 생겼어요*', about: link(p.issue), to, todo: '이슈를 읽고 시작해 주세요', did: '맡긴 사람', at: p.issue.updated_at, roles: issueRoles(p.issue) });
  }
  return null;
}

const OPEN_PRS = `query($owner: String!, $repo: String!) { repository(owner: $owner, name: $repo) { pullRequests(states: OPEN, first: 50) { nodes {
  number title url isDraft createdAt reviewDecision mergeable author { login }
  reviewRequests(first: 20) { nodes { requestedReviewer { ... on User { login } } } }
  latestReviews(first: 20) { nodes { state submittedAt author { login } } }
  timelineItems(last: 1, itemTypes: [READY_FOR_REVIEW_EVENT]) { nodes { ... on ReadyForReviewEvent { createdAt } } }
  commits(last: 1) { nodes { commit { committedDate statusCheckRollup { contexts(first: 50) { nodes { ... on CheckRun { name status conclusion } } } } } } }
} } } }`;

/** 아직 끝나지 않은 일을 모은 알림. 지금의 상태만 보므로 끝난 일은 저절로 빠진다. 남은 일이 없으면 null이다 */
export function remind(prs, { members, now }) {
  const { name, call } = people(members);
  const everyone = Object.keys(members);
  const todos = prs
    .filter((pr) => !pr.isDraft)
    .map((pr) => {
      const author = pr.author?.login;
      const owner = members[author] ? [author] : everyone; // 봇이 올린 PR은 누구든 챙긴다
      const asked = pr.reviewRequests.nodes.map((n) => n.requestedReviewer?.login).filter((l) => members[l]);
      const reviews = (state) => pr.latestReviews.nodes.filter((n) => n.state === state);
      const last = (list) => list.map((n) => n.submittedAt).sort().at(-1);
      const { commit } = pr.commits.nodes[0];
      const checks = (commit.statusCheckRollup?.contexts.nodes ?? []).filter((c) => REQUIRED.includes(c.name));
      // 고친 다음 그 사람에게 다시 부탁했으면 이제 리뷰어 차례다
      const refused = reviews('CHANGES_REQUESTED').filter((n) => !asked.includes(n.author?.login));
      const todo = (who, what, since, label) => ({ pr, who, what, since: since ?? pr.createdAt, label: label ?? who.map(name).join(', ') });

      if (pr.reviewDecision === 'CHANGES_REQUESTED' && refused.length) return todo(owner, '고치고 리뷰 다시 부탁하기', last(refused));
      if (checks.some((c) => c.status === 'COMPLETED' && c.conclusion !== 'SUCCESS')) return todo(owner, '실패한 CI 고치기', commit.committedDate);
      if (pr.reviewDecision === 'APPROVED') {
        const passed = REQUIRED.every((n) => checks.some((c) => c.name === n && c.conclusion === 'SUCCESS'));
        return todo(owner, pr.mergeable === 'CONFLICTING' ? '충돌 풀고 합치기' : passed ? '합치기' : 'CI가 통과하면 합치기', last(reviews('APPROVED')));
      }
      const since = pr.timelineItems.nodes[0]?.createdAt;
      if (asked.length) return todo(asked, '리뷰하기', since);
      return todo(everyone.filter((l) => l !== author), '승인하기', since, members[author] ? `${name(author)} 빼고 누구나` : '누구나');
    })
    .sort((a, b) => a.since.localeCompare(b.since));
  if (!todos.length) return null;

  const waited = (since) => {
    const hours = Math.floor((now - new Date(since)) / 3_600_000);
    return hours < 1 ? '1시간 안 됨' : hours < 24 ? `${hours}시간` : `${Math.floor(hours / 24)}일`;
  };
  return {
    text: `📋 *아직 남은 일 ${todos.length}개*\n${call(todos.flatMap((t) => t.who))}`,
    rows: [['할 사람', '할 일', 'PR', '기다린 시간'], ...todos.map((t) => [t.label, t.what, { text: `#${t.pr.number} ${shortTitle(t.pr.title, 50)}`, url: t.pr.url }, waited(t.since)])],
  };
}

async function main() {
  const { SLACK_WEBHOOK_URL, SLACK_MEMBERS, GH_TOKEN, GITHUB_REPOSITORY, GITHUB_API_URL, GITHUB_EVENT_NAME, GITHUB_EVENT_PATH } = process.env;
  if (!SLACK_WEBHOOK_URL) return console.log('SLACK_WEBHOOK_URL이 없어서 보내지 않는다');
  const api = async (path) => {
    const res = await fetch(`${GITHUB_API_URL}/repos/${GITHUB_REPOSITORY}/${path}`, { headers: { Authorization: `Bearer ${GH_TOKEN}` } });
    if (!res.ok) throw new Error(`GitHub API ${res.status}`);
    return res.json();
  };
  const openPrs = async () => {
    const [owner, repo] = GITHUB_REPOSITORY.split('/');
    const res = await fetch(`${GITHUB_API_URL}/graphql`, { method: 'POST', headers: { Authorization: `Bearer ${GH_TOKEN}` }, body: JSON.stringify({ query: OPEN_PRS, variables: { owner, repo } }) });
    const { data, errors } = await res.json();
    // 일부만 읽고 보내면 남은 일이 빠진다. 차라리 실패한다
    if (!res.ok || errors) throw new Error(`GitHub API ${res.status}: ${errors?.[0]?.message ?? ''}`);
    return data.repository.pullRequests.nodes;
  };
  const members = JSON.parse(SLACK_MEMBERS || '{}');
  const message = ['schedule', 'workflow_dispatch'].includes(GITHUB_EVENT_NAME)
    ? remind(await openPrs(), { members, now: new Date() })
    : await build(GITHUB_EVENT_NAME, JSON.parse(readFileSync(GITHUB_EVENT_PATH, 'utf8')), { members, api });
  if (!message) return console.log('사람이 할 일이 없어서 보내지 않는다');
  const post = (body) => fetch(SLACK_WEBHOOK_URL, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
  const { blocks, ...plain } = payload(message);
  let res = await post({ ...plain, blocks });
  // 표의 모양이 잘못됐다고 하면 글로라도 보낸다. 받은 다음에 난 오류(5xx)는 두 번 갈 수 있어서 다시 보내지 않는다
  if (res.status === 400) {
    console.log(`표를 받지 않아서 글로 보낸다: ${(await res.text()).slice(0, 100)}`);
    res = await post(plain);
  }
  // 주소는 적지 않는다. 기록이 공개된다
  if (!res.ok) throw new Error(`Slack이 받지 않았다: ${res.status}`);
  console.log('보냈다');
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) await main();
