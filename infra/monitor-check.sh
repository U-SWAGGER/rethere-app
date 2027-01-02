#!/usr/bin/env bash
# 모니터링의 설정만 본다. 서비스를 켜지 않아서 금방 끝난다: bash infra/monitor-check.sh
# 진짜로 켜서 알림까지 보는 것은 monitor-test.sh다
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1 # Git Bash가 컨테이너 안의 경로를 Windows 경로로 바꾸지 않게 한다
here=$(pwd -W 2>/dev/null || pwd)

fail() { echo "실패: $1" >&2; exit 1; }
ok() { echo "통과: $1"; }
image() { sed -n "s#.*image: \($1:.*\)#\1#p" compose.monitor.yaml; }
run() { # 이미지, 실행할 것, 넘길 값
  docker run --rm -v "$here/monitor:/m:ro" -w /m --entrypoint "$2" "$1" "${@:3}"
}

GRAFANA_PASSWORD=x docker compose -f compose.monitor.yaml config -q || fail "compose.monitor.yaml"
if (unset GRAFANA_PASSWORD; docker compose --env-file /dev/null -f compose.monitor.yaml config -q 2>/dev/null); then fail "Grafana의 비밀번호가 없어도 켜진다"; fi
ok "compose.monitor.yaml. Grafana의 비밀번호가 없으면 켜지지 않는다"
docker run --rm -v "$here/monitor:/etc/prometheus:ro" --entrypoint promtool "$(image prom/prometheus)" check config /etc/prometheus/prometheus.yml || fail "prometheus.yml"
run "$(image prom/prometheus)" promtool test rules rules.test.yml || fail "rules.test.yml"
ok "Prometheus의 설정과 5xx, p95의 계산"
run "$(image grafana/loki)" /usr/bin/loki -config.file=/m/loki.yaml -verify-config || fail "loki.yaml"
ok "Loki의 설정"
run "$(image grafana/alloy)" /bin/alloy validate /m/config.alloy || fail "config.alloy"
ok "Alloy의 설정"

node -e 'JSON.parse(require("fs").readFileSync("monitor/grafana/dashboards/rethere.json", "utf8"))' || fail "대시보드가 JSON이 아니다"
# 이름을 바꾸고 한쪽을 빠뜨리면 오류 없이 빈 화면이 되고 알림이 울리지 않는다
for name in $(grep -rhoE 'rethere:[a-z0-9_]+:[a-z0-9]+' monitor/grafana | sort -u); do
  grep -qF "record: $name" monitor/rules.yml || fail "대시보드나 알림이 rules.yml에 없는 $name 을 쓴다"
done
ok "대시보드와 알림이 쓰는 계산이 모두 있다"
echo "모두 통과"
