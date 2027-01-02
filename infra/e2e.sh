#!/usr/bin/env bash
# 시연 흐름을 브라우저로 눌러 본다. 배포용 구성을 빈 DB로 새로 켜고 끝나면 모두 지운다: bash infra/e2e.sh
# Docker, Node.js 24, Chrome이 있어야 한다. 실패하면 그때의 화면이 infra/e2e/results에 남는다
set -euo pipefail
cd "$(dirname "$0")"

# .env의 값이 섞이지 않게 모두 여기서 정한다. 비밀번호는 한 번 쓰고 버린다
export POSTGRES_DB=rethere POSTGRES_USER=rethere POSTGRES_PASSWORD
POSTGRES_PASSWORD=$(openssl rand -hex 16)
# 관리 키가 있으면 진짜 카카오를 부를 수 있다
export SPRING_DATASOURCE_URL= KAKAO_ADMIN_KEY= NAVER_CLIENT_ID= NAVER_CLIENT_SECRET= GOOGLE_CLIENT_ID= GOOGLE_CLIENT_SECRET=
export VITE_NAVER_MAP_CLIENT_ID= VITE_KAKAO_JAVASCRIPT_KEY= VITE_SITE_URL= TRUSTED_PROXIES=
export SITE_ADDRESS=http://localhost WEB_BIND=127.0.0.1 HTTP_PORT=18280 HTTPS_PORT=18283 KAKAO_PORT=18281
export E2E_URL=http://localhost:$HTTP_PORT

dc() { docker compose -p rethere-e2e -f compose.deploy.yaml -f e2e/compose.yaml --profile local-db "$@"; }
cleanup() {
  code=$?
  trap - EXIT
  if [ "$code" -ne 0 ]; then
    # 화면 시험이 말한 까닭이 로그에 묻히지 않게 파일에 둔다
    mkdir -p e2e/results
    { dc ps -a; dc logs --no-color --tail 200; } > e2e/results/server.log 2>&1 || true
    echo "실패했다. 화면과 서버 로그: infra/e2e/results" >&2
  fi
  dc down -v --remove-orphans --rmi local >/dev/null 2>&1 || echo "정리하지 못했다: docker compose -p rethere-e2e down -v"
  exit "$code"
}
trap cleanup EXIT

dc down -v --remove-orphans >/dev/null 2>&1 || true # 지난번에 끊겨서 남은 것
(cd e2e && npm ci --no-audit --no-fund) # 오래 걸리는 이미지보다 먼저 해서 일찍 실패한다
dc build
dc up -d --wait --wait-timeout 180
(cd e2e && npx playwright test)
