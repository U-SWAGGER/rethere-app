#!/usr/bin/env bash
# PC에서만 하는 부하 테스트. 빈 DB로 새로 켜서 재고 모두 지운다. 개발용 DB, .env, 배포용 구성과 섞이지 않는다
#   bash infra/load-test.sh quick      빠른 검사 (8분쯤)
#   bash infra/load-test.sh full 3     정식 측정을 세 번 되풀이 (한 번에 23분쯤)
#   bash infra/load-test.sh clean      남은 것 지우기
# 결과는 infra/load/results에 남는다. 읽는 방법은 docs/26에 있다
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1 # Git Bash가 컨테이너 안의 경로를 Windows 경로로 바꾸지 않게 한다

MODE=${1:-quick}
RUNS=${2:-1}
PROJECT=rethere-load
LOCK=load/.running
[[ $MODE =~ ^(quick|full|clean)$ && $RUNS =~ ^[1-9]$ ]] || { echo "쓰는 법: load-test.sh quick|full|clean [되풀이할 수]" >&2; exit 2; }

# .env의 값이 섞이지 않게 모두 여기서 정한다. 비밀번호는 한 번 쓰고 버린다
export POSTGRES_DB=rethere POSTGRES_USER=rethere POSTGRES_PASSWORD GRAFANA_PASSWORD
POSTGRES_PASSWORD=$(openssl rand -hex 16)
GRAFANA_PASSWORD=$(openssl rand -hex 16)
export SPRING_DATASOURCE_URL= KAKAO_ADMIN_KEY= NAVER_CLIENT_ID= NAVER_CLIENT_SECRET= GOOGLE_CLIENT_ID= GOOGLE_CLIENT_SECRET=
export SITE_ADDRESS=http://localhost TRUSTED_PROXIES= VITE_SITE_URL= VITE_NAVER_MAP_CLIENT_ID= VITE_KAKAO_JAVASCRIPT_KEY=
export SERVICE_PROJECT=$PROJECT SERVER_NAME=load SLACK_ALERT_WEBHOOK_URL=
# 서버로 쓸 CPU 2개, DB, 도우미, k6. 서로 겹치지 않게 한다
export SERVER_CPUS=${SERVER_CPUS:-0,1} DB_CPUS=${DB_CPUS:-2,3} HELPER_CPUS=${HELPER_CPUS:-4,5} K6_CPUS=${K6_CPUS:-6-11}
ROOT=$(pwd -W 2>/dev/null || pwd)
export OUT=$ROOT/load

service() { docker compose --env-file load/empty.env -p $PROJECT -f compose.deploy.yaml -f load/compose.service.yaml --profile local-db "$@"; }
monitor() { docker compose --env-file load/empty.env -p $PROJECT-monitor -f compose.monitor.yaml -f load/compose.monitor.yaml "$@"; }
# 이름으로만 고른다. 다른 프로젝트의 것은 건드리지 않는다
clean() {
  monitor down -v --remove-orphans >/dev/null 2>&1 || true
  service --profile k6 --profile sampler down -v --remove-orphans >/dev/null 2>&1 || true
}
if [ "$MODE" = clean ]; then
  clean
  rm -f $LOCK
  echo "지웠다"
  exit 0
fi
if [ -f $LOCK ] && kill -0 "$(cat $LOCK)" 2>/dev/null; then echo "이미 돌고 있다" >&2; exit 1; fi
clean
echo $$ > $LOCK

finish() {
  code=$?
  trap - EXIT INT TERM HUP
  jobs -p | xargs -r kill 2>/dev/null || true
  if [ "$code" -ne 0 ] && [ -n "${DIR:-}" ]; then
    service ps -a > "$DIR/failed.txt" 2>&1 || true
    service logs --no-color --tail 60 >> "$DIR/failed.txt" 2>&1 || true
    echo "실패했다. 기록: infra/$DIR/failed.txt" >&2
  fi
  clean
  rm -f $LOCK
  exit "$code"
}
trap finish EXIT
trap 'exit 130' INT TERM HUP
# 이 스크립트가 강제로 꺼지면(kill -9) 위의 정리가 돌지 않는다. 대신 지켜보다가 지운다
(
  trap '' INT HUP
  trap 'exit 0' TERM
  while kill -0 $$ 2>/dev/null; do sleep 3; done
  [ -f $LOCK ] && [ "$(cat $LOCK)" = $$ ] && clean && rm -f $LOCK
) >/dev/null 2>&1 &

fail() { echo "실패: $1" >&2; exit 1; }
say() { echo "[$(date +%H:%M:%S)] $1"; }
node_() { service exec -T node "$@"; }
sql() { service exec -T db psql -qAtU rethere -d rethere; }

SHA=$(git rev-parse HEAD)
RESULT=load/results/$(date -u +%Y%m%dT%H%M%SZ)-${SHA:0:7}-$MODE
mkdir -p "$RESULT"
say "이미지를 만든다"
OUT=$ROOT/load service build > "$RESULT/build.txt" 2>&1 || { tail -40 "$RESULT/build.txt"; fail "이미지를 만들지 못했다"; }
rm "$RESULT/build.txt"

# 컨테이너마다 정말 걸린 한도. Loki에는 셸이 없어서 안에서 읽지 못한다
limits() {
  docker ps --filter "name=$PROJECT-" --format '{{.Names}}' | sort | while read -r name; do
    inside=$(docker exec "$name" sh -c 'echo "$(cat /sys/fs/cgroup/cpuset.cpus.effective) $(cat /sys/fs/cgroup/memory.max)"' 2>/dev/null) || inside="- -"
    docker inspect "$name" --format "{{.Name}} {{.HostConfig.CpusetCpus}} {{.HostConfig.Memory}} $inside"
  done
}
# docker stats 한 번에 2초쯤 걸린다
watch_containers() {
  while kill -0 $$ 2>/dev/null; do
    at=$(date +%s)000 # macOS의 date는 밀리초를 모른다
    docker ps --filter "name=$PROJECT-" -q | xargs -r docker stats --no-stream --format "$at {{.Name}} {{.CPUPerc}} {{.MemUsage}}" 2>/dev/null || true
    sleep 3
  done
}

for run in $(seq 1 "$RUNS"); do
  DIR=$RESULT/run-$run
  mkdir -p "$DIR"
  export OUT=$ROOT/$DIR
  say "$run/$RUNS 켠다"
  service up -d --wait --wait-timeout 240 >/dev/null 2>&1 || fail "서비스가 켜지지 않는다"
  monitor up -d --wait --wait-timeout 180 >/dev/null 2>&1 || fail "모니터링이 켜지지 않는다"
  node_ node -e 'fetch("https://kauth.kakao.com", { signal: AbortSignal.timeout(3000) }).then(() => process.exit(1), () => process.exit(0))' || fail "밖으로 나갈 수 있다"
  node_ node /load/prepare.mjs "$MODE" || fail "회원과 여행을 만들지 못했다"
  echo 'CREATE EXTENSION IF NOT EXISTS pg_stat_statements; SELECT pg_stat_statements_reset();' | sql >/dev/null
  sql < load/state.sql > "$DIR/state-before.json"
  limits > "$DIR/limits.txt"
  service --profile sampler up -d sampler >/dev/null 2>&1
  watch_containers > "$DIR/containers.txt" &
  watcher=$!

  # k6와 Node가 같은 때에 시작한다
  START=$(($(date +%s) * 1000 + 16000))
  echo $START > "$DIR/start.txt"
  say "$run/$RUNS 섞어서 잰다"
  service exec -T -e START=$START node node /load/live.mjs mix "$MODE" > "$DIR/live-mix.log" 2>&1 &
  live=$!
  service --profile k6 run --rm -T -e START=$START -e MODE="$MODE" -e PREPARED=/out/prepared.json k6 \
    run --quiet --no-usage-report --log-format raw --console-output /out/edits.log /load/k6.js > "$DIR/k6.log" 2>&1 || { tail -20 "$DIR/k6.log"; fail "k6"; }
  wait $live || { cat "$DIR/live-mix.log"; fail "실시간 연결"; }
  sql < load/state.sql > "$DIR/state-mix.json"
  say "$run/$RUNS 실시간 연결만 잰다"
  node_ node /load/live.mjs alone "$MODE" || fail "실시간 연결만 보는 시험"
  sql < load/state.sql > "$DIR/state-alone.json"
  sleep 16 # 마지막 메트릭까지 가져오게 한다
  service exec -T -e START=$START node node /load/collect.mjs "$MODE" || fail "메트릭을 읽지 못했다"
  kill $watcher 2>/dev/null || true
  echo "SELECT json_agg(json_build_array(queryid::text, left(regexp_replace(query, '\s+', ' ', 'g'), 160))) FROM pg_stat_statements WHERE query NOT LIKE '%pg_stat%';" | sql > "$DIR/queries.json"
  service logs --no-log-prefix --no-color backend | { grep -E '"level":"(WARN|ERROR)"' || true; } | cut -c1-600 > "$DIR/backend-problems.log"
  docker inspect $PROJECT-backend-1 $PROJECT-db-1 $PROJECT-web-1 --format '{{.Name}} restarts={{.RestartCount}} oom={{.State.OOMKilled}}' > "$DIR/restarts.txt"
  {
    echo "sha $SHA"
    echo "changed $(git status --porcelain -- ../backend ../frontend compose.deploy.yaml compose.monitor.yaml monitor | wc -l | tr -d ' ')"
    echo "mode $MODE"
    echo "cpu $(service exec -T node sh -c "sed -n 's/^model name[^:]*: //p' /proc/cpuinfo | head -1" | tr -d '\r')"
    docker info --format 'docker {{.ServerVersion}}, {{.OperatingSystem}}, CPU {{.NCPU}}, 메모리 {{.MemTotal}}'
  } > "$DIR/env.txt"
  # 로그인 쿠키가 들어 있다. 서버를 지우면 쓸 수 없지만 남기지 않는다
  rm -f "$DIR/prepared.json"
  clean
  docker run --rm -v "$ROOT/load:/load:ro" -v "$OUT:/out" node:24-slim node /load/report.mjs run /out || fail "결과를 계산하지 못했다"
done
docker run --rm -v "$ROOT/load:/load:ro" -v "$ROOT/$RESULT:/out" node:24-slim node /load/report.mjs all /out
say "끝났다. 결과: infra/$RESULT/report.md"
