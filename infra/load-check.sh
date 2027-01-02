#!/usr/bin/env bash
# 부하 테스트의 스크립트와 설정만 본다. 서비스도 부하도 켜지 않는다: bash infra/load-check.sh
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1 # Git Bash가 컨테이너 안의 경로를 Windows 경로로 바꾸지 않게 한다
ROOT=$(pwd -W 2>/dev/null || pwd)

fail() { echo "실패: $1" >&2; exit 1; }
ok() { echo "통과: $1"; }

for file in load-test.sh load-check.sh load/sampler.sh; do bash -n $file || fail "$file"; done
for file in load/*.mjs; do node --check "$file" || fail "$file"; done
node --test load/lib.test.mjs >/dev/null || fail "load/lib.test.mjs"
ok "스크립트의 문법과 결과를 계산하는 시험"

export POSTGRES_PASSWORD=x GRAFANA_PASSWORD=x OUT=$ROOT/load SERVICE_PROJECT=rethere-load
service=$(docker compose --env-file load/empty.env -p rethere-load -f compose.deploy.yaml -f load/compose.service.yaml --profile local-db --profile k6 --profile sampler config) || fail "load/compose.service.yaml"
monitor=$(docker compose --env-file load/empty.env -p rethere-load-monitor -f compose.monitor.yaml -f load/compose.monitor.yaml config) || fail "load/compose.monitor.yaml"
for config in "$service" "$monitor"; do
  echo "$config" | grep -q 'internal: true' || fail "밖으로 나갈 수 있는 네트워크다"
  if echo "$config" | grep -q 'published:'; then fail "포트를 밖으로 연다"; fi
done
# CPU 한도를 빠뜨린 컨테이너가 있으면 2개보다 많이 쓴다
[ "$(echo "$monitor" | grep -c 'cpuset: 0,1')" = "$(docker compose --env-file load/empty.env -p x -f compose.monitor.yaml config --services | wc -l | tr -d ' ')" ] || fail "모니터링에 CPU를 정하지 않은 컨테이너가 있다"
ok "격리된 네트워크, 열지 않은 포트, CPU 한도"

image=$(sed -n 's/.*image: \(grafana\/k6:.*\)/\1/p' load/compose.service.yaml)
k6() { docker run --rm --network none -v "$ROOT/load:/load:ro" "$image" "$@" 2>&1; }
for mode in quick full; do k6 inspect -e MODE=$mode /load/k6.js >/dev/null || fail "k6.js ($mode)"; done
ok "k6가 시나리오를 읽는다"
for url in https://example.com http://localhost.example.com http://localhost@example.com; do
  out=$(k6 inspect -e BASE_URL=$url /load/k6.js) && fail "$url 에서도 시작한다"
  echo "$out" | grep -q 'localhost가 아니면 시작하지 않는다' || fail "$url 을 다른 까닭으로 거절했다"
done
ok "localhost가 아니면 시작하지 않는다"
echo "모두 통과"
