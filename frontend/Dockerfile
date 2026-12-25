# 배포용 화면 이미지. 화면 파일과 길을 나누는 Caddy가 들어 있다. 켜는 방법은 infra/README.md에 있다
FROM node:24-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM caddy:2-alpine
COPY Caddyfile /etc/caddy/Caddyfile
COPY --from=build /app/dist /srv
