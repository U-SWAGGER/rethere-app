#!/usr/bin/env bash
# 모니터링을 서비스와 함께 새로 켜서 확인하고 모두 지운다: bash infra/monitor-test.sh
# 설정이 맞는지만 빨리 보는 것은 monitor-check.sh다
# 진짜 Slack으로 보내지 않고 가짜 서버가 받는다. 알림이 오고 풀리는 것까지 기다려서 5분쯤 걸린다
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1 # Git Bash가 컨테이너 안의 경로를 Windows 경로로 바꾸지 않게 한다

export POSTGRES_DB=rethere POSTGRES_USER=rethere POSTGRES_PASSWORD GRAFANA_PASSWORD
POSTGRES_PASSWORD=$(openssl rand -hex 16)
GRAFANA_PASSWORD=$(openssl rand -hex 16)
export SPRING_DATASOURCE_URL= KAKAO_CLIENT_ID= KAKAO_CLIENT_SECRET= KAKAO_ADMIN_KEY= WEB_BIND=127.0.0.1 HTTP_PORT=18081 HTTPS_PORT=18444
export SITE_ADDRESS=http://localhost TRUSTED_PROXIES= VITE_SITE_URL=
export SERVICE_PROJECT=rethere-montest GRAFANA_PORT=13000 SERVER_NAME=test
export SLACK_ALERT_WEBHOOK_URL=http://fake-slack:8000/hook
HTTP=http://localhost:$HTTP_PORT
GRAFANA=http://127.0.0.1:$GRAFANA_PORT
NODE_IMAGE=$(sed -n 's/^FROM \(node:[^ ]*\).*/\1/p' ../frontend/Dockerfile | head -1)

service() { docker compose -p "$SERVICE_PROJECT" -f compose.deploy.yaml --profile local-db "$@"; }
monitor() { docker compose -p rethere-montest-monitor -f compose.monitor.yaml "$@"; }
clean() {
  docker rm -f rethere-montest-slack >/dev/null 2>&1 || true
  monitor down -v --remove-orphans >/dev/null 2>&1 || true
  service down -v --remove-orphans --rmi local >/dev/null 2>&1 || true
}
finish() {
  code=$?
  trap - EXIT
  if [ "$code" -ne 0 ]; then
    monitor ps -a || true
    monitor logs --no-color 2>&1 | grep -iE 'level="?(warn|error)' | tail -20 || true
    service logs --no-color backend 2>&1 | grep -v '"level":"INFO"' | tail -20 || true
  fi
  clean
  exit "$code"
}
trap finish EXIT
fail() { echo "실패: $1" >&2; exit 1; }
ok() { echo "통과: $1"; }
get() { curl -s --max-time 10 "$@"; }
grafana() { get -u "admin:$GRAFANA_PASSWORD" "$@"; }
until_ok() { # 기다릴 초, 무엇을, 명령
  local end=$((SECONDS + $1)) name=$2
  shift 2
  until "$@" >/dev/null 2>&1; do
    [ "$SECONDS" -lt "$end" ] || fail "$name"
    sleep 2
  done
  ok "$name"
}
prom() { monitor exec -T prometheus wget -qO- "http://127.0.0.1:9090/api/v1/query?query=$1"; }
loki() { # LogQL. 최근 한 시간
  grafana -G "$GRAFANA/api/datasources/proxy/uid/loki/loki/api/v1/query_range" --data-urlencode "query=$1" --data-urlencode limit=1000
}
slack() { docker logs rethere-montest-slack 2>/dev/null; }

clean
built=$(service build 2>&1) || { echo "$built" | tail -40; fail "이미지를 만들지 못했다"; }
service up -d --wait --wait-timeout 180 >/dev/null 2>&1 || fail "서비스가 켜지지 않는다"
monitor up -d --wait --wait-timeout 180 >/dev/null 2>&1 || fail "모니터링이 켜지지 않는다"
docker run -d --name rethere-montest-slack --network rethere-montest-monitor_default --network-alias fake-slack "$NODE_IMAGE" \
  node -e 'require("http").createServer((q,s)=>{let b="";q.on("data",d=>b+=d).on("end",()=>{console.log(b);s.end("ok")})}).listen(8000)' >/dev/null
ok "서비스와 모니터링이 켜진다"

published=$(docker ps --filter label=com.docker.compose.project=rethere-montest-monitor --format '{{.Label "com.docker.compose.service"}} {{.Ports}}' | grep -e '->' || true)
[ "$(echo "$published" | wc -l)" = 1 ] && [[ $published == "grafana 127.0.0.1:"* ]] || fail "Grafana가 아닌 것도 포트를 열었거나 밖에서 열린다: $published"
ok "포트는 Grafana만, 이 PC 안에서만 연다"
[ "$(get -o /dev/null -w '%{http_code}' "$HTTP/actuator/prometheus")" = 404 ] || fail "메트릭이 밖에서 열린다"
[ "$(get -o /dev/null -w '%{http_code}' -u admin:admin "$GRAFANA/api/org")" = 401 ] || fail "기본 비밀번호로 열린다"
[ "$(get -o /dev/null -w '%{http_code}' "$GRAFANA/api/dashboards/uid/rethere")" = 401 ] || fail "로그인하지 않아도 대시보드가 열린다"
[ "$(grafana -o /dev/null -w '%{http_code}' "$GRAFANA/api/dashboards/uid/rethere")" = 200 ] || fail "대시보드가 없다"
ok "메트릭은 밖에서 열리지 않고 Grafana는 비밀번호가 있어야 열린다"

# 지어낸 열쇠와 밖에서 보낸 IP가 로그에 가지 않는지
key="montest-key-$(openssl rand -hex 8)"
for i in 1 2 3 4 5 6 7 8; do get -o /dev/null "$HTTP/api/works"; done
id=$(get -D - -o /dev/null "$HTTP/api/shared/$key?q=$key" | tr -d '\r' | sed -n 's/^[Xx]-[Rr]equest-[Ii]d: //p')
[ -n "$id" ] || fail "답에 요청 번호가 없다"
found() { loki "{app=\"rethere\"} |= \"$id\"" | grep -F '/api/shared/{key}'; }
until_ok 30 "요청 번호로 Loki에서 로그를 찾는다" found
all=$(loki '{app=~".+"}')
if echo "$all" | grep -F "$key" >/dev/null; then fail "Loki에 주소의 열쇠가 있다"; fi
if echo "$all" | grep -E '"(client_ip|remote_ip|filename|service_name)"' >/dev/null; then fail "Loki에 IP나 정하지 않은 라벨이 있다"; fi
labels=$(grafana "$GRAFANA/api/datasources/proxy/uid/loki/loki/api/v1/labels" | grep -o '"data":.*' | tr -dc 'a-z,' | sed 's/^data//')
[ "$labels" = "app,level,server" ] || fail "라벨이 app, level, server가 아니다: $labels"
monitor exec -T alloy sh -c '[ "$(id -u)" != 0 ] && [ ! -e /var/run/docker.sock ] && [ ! -e /var/log/caddy ] && ! touch /logs/x 2>/dev/null' || fail "Alloy가 로그 파일 말고도 볼 수 있거나 고칠 수 있다"
ok "Loki에 열쇠와 IP가 없고 라벨은 셋뿐이다"

up() { prom 'up%7Bjob%3D%22backend%22%7D' | grep '"1"\]'; }
until_ok 30 "Prometheus가 백엔드에서 메트릭을 가져온다" up
requests() { prom 'rethere:http_requests:5m%20%3E%200' | grep '"value"'; }
until_ok 45 "요청을 센다" requests
# 응답 시간은 처음 센 뒤에 온 요청이 있어야 나온다
for i in 1 2 3 4 5 6 7 8; do get -o /dev/null "$HTTP/api/works"; done
p95() { prom 'rethere:http_p95_seconds:5m%20%3E%200' | grep '"value"'; }
until_ok 45 "응답 시간을 센다" p95

# 대시보드의 모든 칸을 Grafana가 정말 계산할 수 있는지
docker run --rm -i --network rethere-montest-monitor_default -e PASSWORD="$GRAFANA_PASSWORD" "$NODE_IMAGE" node --input-type=module - <<'JS' || fail "대시보드의 칸에 오류가 있다"
const headers = { authorization: 'Basic ' + btoa('admin:' + process.env.PASSWORD), 'content-type': 'application/json' };
const grafana = 'http://grafana:3000/api/';
const { dashboard } = await (await fetch(grafana + 'dashboards/uid/rethere', { headers })).json();
async function problem(panel) {
  const queries = panel.targets.map((t) => ({ ...t, expr: t.expr.replaceAll('$requestId', ''), intervalMs: 15000, maxDataPoints: 100 }));
  const answer = await (await fetch(grafana + 'ds/query', { method: 'POST', headers, body: JSON.stringify({ queries, from: 'now-15m', to: 'now' }) })).json();
  for (const { refId } of queries) {
    const r = answer.results?.[refId];
    const empty = !r?.frames?.some((f) => f.data.values[0]?.length);
    // 오류 로그는 없는 것이 맞고, 4xx와 5xx는 아직 없을 수 있다
    if (r?.error || !r || (empty && !['오류 로그', '요청 수'].includes(panel.title))) return `  ${panel.title}: ${r?.error ?? '비어 있다'}`;
  }
}
// 그래프는 15초마다 한 점이라, 방금 생긴 값은 다음 점부터 나온다
let bad = [];
for (let i = 0; i < 10; i++) {
  bad = (await Promise.all(dashboard.panels.map(problem))).filter(Boolean);
  if (!bad.length) process.exit(0);
  await new Promise((done) => setTimeout(done, 5000));
}
console.log(bad.join('\n'));
process.exit(1);
JS
ok "대시보드의 모든 칸에 값이 나온다"
rules=$(grafana "$GRAFANA/api/prometheus/grafana/api/v1/rules")
[ "$(echo "$rules" | grep -o '"health":"ok"' | wc -l)" -ge 3 ] || fail "알림 세 개가 계산되지 않는다"
[ -z "$(slack)" ] || fail "아무 일도 없는데 알림이 갔다"
ok "알림 세 개가 계산되고, 평소에는 조용하다"

# 표의 이름을 잠깐 바꿔 진짜 500을 낸다
sql() { service exec -T db psql -qU rethere -d rethere -c "$1" >/dev/null; }
sql 'ALTER TABLE works RENAME TO works_away'
for i in 1 2 3 4 5 6 7 8 9 10; do get -o /dev/null "$HTTP/api/works"; done
sql 'ALTER TABLE works_away RENAME TO works'
told() { slack | grep -F "$1" | grep -F "$2"; }
until_ok 90 "5xx가 늘면 Slack으로 알린다" told 장애 "5xx가 늘어남"

service stop backend >/dev/null 2>&1
until_ok 180 "백엔드를 끄면 Slack으로 알린다" told 장애 "서버가 응답하지 않음"
service start backend >/dev/null 2>&1
until_ok 180 "다시 켜면 풀렸다고 알린다" told 풀림 "서버가 응답하지 않음"
if slack | grep -E "$key|$id|DatasourceError|DatasourceNoData" >/dev/null; then fail "Slack에 보내지 않기로 한 것이 갔다"; fi
ok "Slack에 열쇠와 요청 번호가 가지 않는다"

monitor down >/dev/null 2>&1
[ "$(get -o /dev/null -w '%{http_code}' "$HTTP/api/works")" = 200 ] || fail "모니터링을 끄니 서비스가 멈췄다"
get "$HTTP/actuator/health" | grep '"status":"UP"' >/dev/null || fail "모니터링을 끄니 서버가 UP이 아니다"
ok "모니터링을 꺼도 서비스는 그대로다"
echo "모두 통과"
