# 배포용 화면 이미지. 화면 파일과 길을 나누는 Caddy가 들어 있다. 켜는 방법은 infra/README.md에 있다
FROM node:24-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# 화면 파일에 들어가 누구나 볼 수 있는 값이다. 비밀값을 이렇게 넣지 않는다
ARG VITE_NAVER_MAP_CLIENT_ID=
ARG VITE_KAKAO_JAVASCRIPT_KEY=
ARG VITE_SITE_URL=
RUN npm run build

# 버전을 올리면 로그에 새 칸이 생길 수 있다. bash infra/access-log-test.sh를 다시 돌린다 (docs/22의 5장)
FROM caddy:2.11.9-alpine AS server
COPY Caddyfile /etc/caddy/Caddyfile
COPY --chmod=755 web-start.sh /usr/local/bin/web-start
# 접속 기록을 두는 곳. IP가 있어서 root만 읽는다
RUN mkdir -m 700 /var/log/caddy
CMD ["web-start"]

FROM server
COPY --from=build /app/dist /srv
