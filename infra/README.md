# 켜는 방법

| 무엇 | 파일 | 쓰임 | 프로젝트 이름 |
| --- | --- | --- | --- |
| 개발용 DB | `compose.yaml` | 매일 개발할 때. 백엔드와 화면은 PC에서 바로 켠다 ([README](../README.md)) | `rethere` |
| 배포용 구성 | `compose.deploy.yaml` | 배포할 때와 같은 모양을 PC에서 확인할 때, 서버에 올릴 때 | `rethere-deploy` |
| 서버 준비 | `server-setup.sh` | 새 EC2를 만들 때 붙여 넣는다. Docker, Compose, 스왑을 준비한다. 아래의 "서버에 올리는 순서" | - |
| 모니터링 | `compose.monitor.yaml` | 배포용 구성의 메트릭과 로그를 볼 때. 아래의 "모니터링" | `rethere-monitor` |
| 자동 확인 | `smoke.sh` | 배포용 구성을 빈 DB로 켜서 확인하고 지운다. GitHub에서도 이것을 돌린다(`.github/workflows/smoke.yml`) | `rethere-smoke` |

프로젝트 이름이 달라 컨테이너와 DB 볼륨이 섞이지 않는다. 배포용 구성을 지워도 개발용 데이터는 남는다.

## 배포용 구성을 PC에서 켜기

Docker가 필요하다. 저장소 맨 위에서 실행한다. Windows(PowerShell, Git Bash), macOS, Linux에서 명령이 같다.

```bash
cp .env.example .env      # 이미 있으면 하지 않는다. POSTGRES_PASSWORD를 영문과 숫자로 채운다
docker compose --env-file .env -f infra/compose.deploy.yaml --profile local-db up -d --build --wait
```

http://localhost 를 연다. `127.0.0.1`이나 휴대폰에서는 열리지 않는다. 서버 상태는 http://localhost/actuator/health 다.

```bash
docker compose --env-file .env -f infra/compose.deploy.yaml --profile local-db ps              # 상태
docker compose --env-file .env -f infra/compose.deploy.yaml --profile local-db logs backend    # 로그
docker compose --env-file .env -f infra/compose.deploy.yaml --profile local-db down            # 끄기. DB와 사진은 남는다
docker compose --env-file .env -f infra/compose.deploy.yaml --profile local-db down -v         # 확인용 DB와 사진까지 지우기
```

- 끄지 않으면 Docker를 다시 켤 때 백엔드와 화면도 함께 켜진다.
- 80이나 443을 다른 프로그램이 쓰면 `.env`에 `HTTP_PORT=8088`, `HTTPS_PORT=8443`처럼 적고 http://localhost:8088 을 연다.
- Windows에서 `Read access to path` 오류로 빌드가 멈추면 터미널의 경로가 소문자 `c:`로 열린 것이다. Docker가 대문자와 다르게 본다. PowerShell에서 `cd C:\...`처럼 대문자로 다시 들어가서 켠다.
- 확인용 DB의 비밀번호는 처음 켤 때 정해진다. `.env`의 비밀번호를 바꿨으면 `down -v`를 하고 다시 켠다.

자동 확인은 `.env` 없이 된다. Windows에서는 Git Bash에서 실행한다.

```bash
bash infra/smoke.sh
bash infra/access-log-test.sh   # 접속 기록의 보관 기간과 Caddy의 로그만. Caddy의 버전이나 설정을 고쳤을 때
bash infra/monitor-check.sh     # 모니터링의 설정만. 금방 끝난다. CI도 돌린다
bash infra/monitor-test.sh      # 모니터링을 켜서 Slack 알림까지. 5분쯤 걸린다. GitHub에서는 관련 파일이 바뀐 PR과 손으로 켤 때만 돈다(`.github/workflows/monitor.yml`)
```

## 구성

```text
브라우저 → web (Caddy) ─ /api, /api/*, /actuator/health, /sitemap.xml → backend → DB, 사진 볼륨
                       ├ /works, /works/번호, /places/번호 → backend가 이름과 목록을 넣은 화면. 없는 번호는 404
                       ├ 나머지 /actuator*             → 404
                       └ 나머지                        → 화면. 없는 주소는 같은 화면에 상태만 404
```

- 백엔드는 web의 8081에서 화면 파일을 읽어 간다. 이 포트는 컨테이너끼리만 쓰고 밖으로 열지 않는다.
- 새 화면 주소를 `router.tsx`에 더하면 `Caddyfile`에도 더한다. 빠뜨리면 프론트엔드 시험이 실패한다.
- 밖으로 여는 포트는 web의 80과 443뿐이다. PC에서는 그 PC에서만 열린다. 모든 포트는 아래 "서버와 포트"에 있다.
- **백엔드의 포트를 밖으로 열지 않는다.** 백엔드는 Caddy가 알려 준 원래 주소를 믿는다. 바로 열면 다른 사람이 이 값을 속일 수 있다.
- 올린 사진은 `photos` 볼륨에 있고 백엔드에만 연결한다. web에서는 보이지 않는다. 백엔드는 root가 아닌 사용자(번호 10001)로 켜지고, 이 폴더의 주인이다. **번호를 바꾸면 전에 만든 볼륨에 쓸 수 없다.**
- `.env`의 `PHOTO_DIR`은 PC에서 개발할 때만 쓴다. 배포용 구성에서는 늘 `/photos`다.
- 쿠키의 `Secure`는 따로 켜지 않는다. 사용자가 https로 연 요청이면 저절로 붙고, http://localhost 에서는 붙지 않는다. 앞에 CloudFront가 있으면 아래의 설정이 맞아야 붙는다.

## 모니터링

Prometheus, Loki, Alloy, Grafana를 켠다. 무엇을 모으고 언제 알리는지는 [docs/22](../docs/22-메트릭과로그.md) 7장에 있다. **배포 서버에는 아직 올리지 않았다** (#72).

1. `.env`에 `GRAFANA_PASSWORD`를 적는다. 비우면 켜지지 않는다. 처음 켤 때 정해지므로, 나중에 바꾸려면 Grafana의 화면에서 바꾼다.
2. 배포용 구성을 먼저 켠다 (위).
3. 모니터링을 켠다.

   ```bash
   docker compose --env-file .env -f infra/compose.monitor.yaml up -d --wait
   docker compose --env-file .env -f infra/compose.monitor.yaml down      # 끄기. 모은 것은 남는다
   ```

4. http://localhost:3000 에서 `admin`과 위의 비밀번호로 들어간다. 켜자마자 대시보드가 나온다.

- **Slack:** Slack에서 Incoming Webhook을 만들어 `.env`의 `SLACK_ALERT_WEBHOOK_URL`에 적고 `up -d`를 다시 한다. 이 주소를 아는 사람은 누구나 그 채널에 글을 쓸 수 있으므로 비밀값이다. 비우면 알림이 아무 데도 가지 않는다.
- 밖으로 여는 포트는 없다. Grafana도 그 PC(서버) 안에서만 열린다. 서버의 것은 자기 PC로 포트를 이어서 본다.
- 배포용 구성을 끄면(`down`) 모니터링이 쓰고 있는 네트워크를 지우지 못했다는 말이 나온다. 그대로 두고 다시 켜면 된다.
- **배포용 구성에 `down -v`를 하려면 모니터링을 먼저 끈다.** 로그의 볼륨을 함께 쓴다.

## 서버와 포트

켜는 서버와 여는 포트를 한곳에 모은다 (#236). 표에 없는 포트가 필요하면 까닭과 함께 여기에 먼저 더한다.

**아직 확정하지 않았다.** "지금"이 "있음"인 것만 실제로 있다. [제안]은 다른 직군의 의견과 2026-12-31의 AWS 수업을 듣고 정한다. AWS에는 아직 아무것도 만들지 않았다. 리전은 서울(`ap-northeast-2`)을 쓴다. 필요한 AWS 권한은 여기가 아니라 #249에서 관리한다.

| 서버 | 하는 일 | 포트 | 접속하는 곳 | 켜는 곳 | 지금 |
| --- | --- | --- | --- | --- | --- |
| web (Caddy) | 화면을 주고 길을 나눈다 | 80, 443 | 모두 | PC, 배포 서버 | 있음 |
| web의 화면 파일 | 백엔드가 화면을 읽어 간다 | 8081 | backend | PC, 배포 서버 | 있음 |
| web의 Caddy 관리 | 켜졌는지 본다 | 2019 | web 컨테이너 안 | PC, 배포 서버 | 있음 |
| backend | API | 8080 | web | PC, 배포 서버 | 있음 |
| DB (PostgreSQL 18) | 서비스 데이터 | 5432 | backend | PC는 컨테이너, 배포는 RDS | PC만 있음 |
| backend의 관리 포트 | 메트릭과 상태 (Actuator) | 8082 [제안] | Prometheus, web(`/actuator/health`만) | PC, 배포 서버 | 없음 (#239). 8080을 함께 쓴다 |
| Prometheus | 메트릭을 모은다 | 9090 [제안] | Grafana | PC, 배포 서버 | 없음 (#239) |
| Loki | 로그를 모은다 | 3100 [제안] | Grafana, 로그를 보내는 것 | PC, 배포 서버 | 없음 (#239) |
| Grafana | 모은 것을 본다 | 3000 [제안] | 그 서버 안에서만 (`127.0.0.1`) | PC, 배포 서버 | 없음 (#239) |

PC에서 개발할 때는 Vite(5173), 백엔드(8080), 개발용 DB(5432)를 쓴다. 개발용 DB는 그 PC에서만 열린다.

백엔드가 밖으로 부르는 곳은 카카오, 네이버, 구글이다. 모두 443으로 나간다. 챗봇(#231)은 Google Gemini의 Flash-Lite 계열을 쓸 예정이고, 정확한 모델과 크레딧은 아직 확인하지 않았다.

### 배포 서버에서 밖으로 여는 포트 [제안]

| 포트 | 까닭 |
| --- | --- |
| 80 | 화면과 API. https를 쓰면 443으로 보내고, 인증서를 받을 때도 쓴다 |
| 443 | https. 로그인 쿠키를 지키려면 있어야 한다 |

- 이 둘 말고는 열지 않는다. https 주소를 만드는 방법에 따라 더 줄 수 있다 (아래).
- SSH(22)는 열지 않고 AWS의 Session Manager로 들어간다. 권한을 받지 못하면 22를 담당자의 IP에만 연다.
- Grafana는 Session Manager나 SSH의 포트 전달로 자기 PC에 이어서 본다.
- RDS는 "퍼블릭 액세스"를 끄고, 서버의 보안 그룹에서 오는 5432만 받는다.

### https 주소를 정할 때 볼 것

도메인은 사지 않기로 했다 [결정, 2026-12-28]. **CloudFront를 쓸지는 AWS 수업을 듣고 정한다** [결정, 2026-12-29]. 쓴다면 아래를 모두 확인한다. AWS의 조건은 2026-12-30에 공식 문서에서 봤고, 실제로 해 본 것은 없다.

| 볼 것 | 확인할 내용 |
| --- | --- |
| 원본 서버까지의 https | CloudFront는 공인 인증서만 받고, 인증서의 이름이 원본의 주소와 맞아야 한다. 스스로 만든 인증서는 안 된다 ([문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/using-https-cloudfront-to-custom-origin.html)). 도메인 없이 어떻게 할지, 인터넷을 거치지 않는 [VPC 원본](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-vpc-origins.html)이 나은지 견준다. 원본까지 http로 두면 그 구간의 로그인 쿠키가 암호화되지 않는다 |
| EC2 직접 접근 차단 | CloudFront를 거치지 않고 EC2의 주소로 열리지 않아야 한다. VPC 원본이면 EC2를 밖에서 닿지 않는 서브넷에 둘 수 있다. 아니면 보안 그룹에서 CloudFront의 IP 목록만 받는다. 이 목록은 다른 사람의 CloudFront도 함께 쓰므로, 우리 것인지 가리는 머리말도 검사한다 |
| OAuth Redirect URI | 백엔드는 사용자가 연 주소로 `/api/login/callback/{kakao,naver,google}`을 만든다. CloudFront의 주소가 그대로 나와야 하고, 세 콘솔에 그 주소를 등록한다 |
| Secure 쿠키 | 백엔드는 Caddy가 알려 준 원래 주소가 https일 때만 `Secure`를 붙인다. Caddy가 http로 받으면 http라고 알려서 `Secure`가 빠진다. 사용자가 https로 열었다는 것을 백엔드까지 넘기는 설정이 필요하다 |
| CSRF | `XSRF-TOKEN` 쿠키와 `X-XSRF-TOKEN` 머리말이 빠지지 않고 오가야 한다 |
| 캐시 정책 | `/api`, `/actuator/health`, `/sitemap.xml`, `/works`, `/places`는 저장하지 않는다. 저장하면 남의 응답이 보이거나, 숨긴 장소가 남을 수 있다. `/assets`만 저장한다 |
| SSE 연결 | 함께 편집은 `/api/trips/{번호}/events`를 계속 열어 둔다. CloudFront는 기본으로 30초 동안 아무것도 오지 않으면 끊는다 ([문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/DownloadDistValuesOrigin.html)). 서버는 20초마다 신호를 보낸다. 5분 넘게 이어지는지, 신호가 모였다가 늦게 오지 않는지 본다 (#32) |

### 배포 서버의 크기 [제안]

**처음에는 메모리 4GB, 디스크 30GB로 시작해 본다.** 운영 사양으로 정한 것이 아니다. 배포한 뒤 실제로 쓰는 양을 보고 바꾼다.

2026-12-30에 PC에서 배포용 구성과 모니터링을 함께 켜고 쟀다.

| 묶음 | 메모리 |
| --- | --- |
| backend 341MB, web 21MB | 약 360MB |
| Grafana 262MB, Loki 52MB, Prometheus 41MB | 약 360MB |
| DB. 배포할 때는 RDS라 서버에서 쓰지 않는다 | 약 100MB |

- **잰 조건:** Windows의 Docker Desktop(코어 16개). 메모리 한도는 backend 1GB, 모니터링은 하나에 512MB. 초기 데이터만 있는 DB. 로그인하지 않고 장소 목록 1,500번과 작품 화면 600번을 20개씩 함께 보낸 뒤 한 번 쟀다.
- **모르는 것:** 운영체제와 Docker가 쓰는 양, 오래 켜 둔 뒤의 양, 로그인, 사진 올리기, 실시간 연결, 많은 사람이 함께 쓸 때. 모니터링은 켜기만 했고 우리 메트릭과 로그를 모으지 않았다. EC2는 CPU도 달라서 속도는 이 결과로 알 수 없다.
- 디스크는 모니터링 이미지만 약 2.6GB였다. 사진, 로그, 모은 메트릭이 얼마나 쌓일지는 재지 않았다.
- 부하 테스트(#240)를 하면 이 표를 다시 쓴다.

### 모니터링을 두는 곳 [제안]

서비스와 같은 EC2에 둔다. 서버를 하나 더 켜면 서버 비용이 거의 두 배다. 대신 아래를 지킨다. 만드는 것은 #239에서 한다.

- **Compose 파일을 나눈다.** 모니터링을 끄거나 모니터링이 망가져도 서비스는 그대로 켜져 있다. 컨테이너마다 메모리 한도를 둔다.
- **로그의 용량을 제한한다.** Docker는 기본으로 로그를 끝없이 쌓는다. 컨테이너마다 파일의 크기와 수를 정하고, Loki와 Prometheus에는 보관 기간과 용량을 정한다. 접속 기록은 90일 보관한다 (#238).
- **서버 밖에서도 상태를 본다.** EC2가 멈추면 그 안의 모니터링과 알림도 멈춘다. 밖에서 `/actuator/health`를 확인하고 Slack으로 알리는 것을 따로 둔다. 무엇으로 할지는 정하지 않았다.
- 4GB를 쓸 수 없으면 모니터링은 PC에서만 켠다.

### 환경마다 하는 일

| 환경 | 하는 일 | 하지 않는 일 |
| --- | --- | --- |
| 개발 (PC, `compose.yaml`) | 매일 개발 | 진짜 사용자의 정보 넣기 |
| 배포용 구성 (PC, `compose.deploy.yaml`) | 배포 전 확인, 시연용 DB(#222), **부하 테스트(#240)** | 진짜 사용자의 정보 넣기 |
| 배포 서버 | 서비스, 시연 | **부하 테스트**, 서비스 DB에 시연용 리뷰 넣기 |

**부하 테스트는 PC에서만 한다.** 배포 서버에서 하면 시연과 실제 사용자에게 영향을 주고 비용이 늘 수 있다.

배포한 주소에서 시연할 때는 같은 RDS 안에 시연용 데이터베이스를 따로 만들고 `SPRING_DATASOURCE_URL`을 바꿔서 켠다 [제안].

### 따로 켜지 않으려는 서버 [제안, 의견을 받는 중]

**팀이 정한 것이 아니다.** 아래 직군의 의견을 듣고 정한다.

| 서버 | 대신 하려는 것 | 의견을 들을 직군 |
| --- | --- | --- |
| 검수용 서버 | PC의 배포용 구성에서 보고, 배포한 주소에서 한 번 더 본다 (#246) | QA |
| n8n | 설문을 Google Form으로 받는다 (#241) | 데이터·VoC |
| 서비스 지표 전용 서버 | 가입과 핵심 행동을 관리자 화면에서 본다 (#243) | 데이터·VoC |
| 랜딩 서버 | 이미 있는 Vercel의 미리보기를 쓴다 (#262) | 그로스 |

## 환경 변수

**켤 때 읽는 것.** 저장소 맨 위의 `.env`에 적는다. 바꾸면 `up -d`를 다시 한다. 이미지는 다시 만들지 않는다.

| 이름 | 비우면 | 서버에서 |
| --- | --- | --- |
| `POSTGRES_PASSWORD` | 켜지지 않는다 | RDS의 마스터 암호. PC의 `.env`에 있는 개발용 값이 아니다 |
| `POSTGRES_USER` | `rethere` | DB 사용자 |
| `POSTGRES_DB` | `rethere` | 쓰지 않는다. 아래 주소에 적는다 |
| `SPRING_DATASOURCE_URL` | 확인용 DB | `jdbc:postgresql://<DB 주소>:5432/<DB 이름>?sslmode=require` |
| `KAKAO_CLIENT_ID`, `KAKAO_CLIENT_SECRET` | 켜지지만 로그인이 안 된다 | 카카오의 REST API 키와 클라이언트 시크릿 |
| `KAKAO_ADMIN_KEY` | 켜지고 탈퇴도 되지만 카카오에 연결이 남는다 | 카카오의 어드민 키. 실제 사용자를 받기 전에 꼭 적는다 |
| `NAVER_CLIENT_ID`, `NAVER_CLIENT_SECRET` | 켜지지만 네이버 로그인이 안 된다 | 네이버 애플리케이션의 키 |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | 켜지지만 구글 로그인이 안 된다 | 구글 OAuth 클라이언트의 키 |
| `SITE_ADDRESS` | `http://localhost` | CloudFront를 쓰면 `http://`까지 적는다 (`http://<CloudFront 주소>`). 도메인만 적으면 (`example.com`) Caddy가 인증서를 받아 https를 켠다 |
| `TRUSTED_PROXIES` | 아무도 믿지 않는다 | CloudFront가 들어오는 IP 범위. 여러 개면 빈칸으로 나눈다. 아래의 "앞에 CloudFront를 둘 때" |
| `WEB_BIND` | `127.0.0.1` | `0.0.0.0` |
| `GRAFANA_PASSWORD` | 모니터링이 켜지지 않는다 | Grafana의 `admin` 비밀번호 |
| `SLACK_ALERT_WEBHOOK_URL` | 알림이 가지 않는다 | 장애 알림을 보낼 Slack 웹훅 |
| `SERVER_NAME` | `pc` | 로그에 붙는 서버의 이름. 예: `aws` |
| `GRAFANA_PORT` | `3000` | 비워 둔다 |
| `HTTP_PORT`, `HTTPS_PORT` | `80`, `443` | 비워 둔다. 인증서를 받으려면 80과 443이어야 한다 |

**이미지를 만들 때 들어가는 것.** `VITE_NAVER_MAP_CLIENT_ID`, `VITE_KAKAO_JAVASCRIPT_KEY`, `VITE_SITE_URL` 셋이다. 첫째는 네이버 지도의 Client ID이고, 비우면 지도 자리에 "지도를 불러오지 못했어요"가 나온다. 둘째는 카카오의 JavaScript 키이고, 비우면 "카카오톡으로 초대"가 보이지 않는다. 셋째는 배포한 주소이고, `https://`부터 적고 끝에 `/`를 붙이지 않는다 (`https://example.com`). 비우면 카카오톡이나 SNS에 주소를 보냈을 때 이미지가 나오지 않는다. `VITE_`로 시작하는 값은 화면 파일에 그대로 들어가 **누구나 볼 수 있고**, 바꾸면 이미지를 다시 만들어야 한다. 비밀값을 넣지 않는다. 배포하는 주소는 네이버 클라우드 콘솔의 Web 서비스 URL에 더해야 지도가 나온다.

**비밀값:** `docker compose config`와 `docker inspect`는 비밀번호를 그대로 보여준다. 결과를 채팅이나 이슈에 붙이지 않는다. Dockerfile의 `ARG`와 `ENV`에도 비밀값을 넣지 않는다. 이미지에 남는다.

## 키가 올라갔을 때

CI의 `secret scan`이 PR의 모든 커밋에서 키를 찾는다. **걸렸다면 이미 GitHub에 올라간 뒤다.** 커밋을 지우는 것만으로는 부족하다. PR의 커밋은 브랜치를 지워도 GitHub에 남고, 공개 저장소의 키는 올린 직후에 수집되기도 한다.

1. **키를 먼저 폐기하고 새로 만든다.** 그 키를 만든 콘솔(카카오, 네이버, 구글, 공공데이터포털, AWS 등)에서 한다. DB 비밀번호는 DB에서 바꾼다. 새 키는 `.env`에만 적는다.
2. **팀에 알린다.** 어떤 키가, 언제, 어느 PR에 올라갔는지만 적는다. 키는 적지 않는다.
3. **쓰인 흔적을 본다.** 콘솔의 사용량과 접속 기록, 비용에 모르는 것이 있는지 본다.
4. **폐기한 뒤에 검사를 통과시킨다.** 다음 커밋에서 지우면 앞의 커밋에 남아 계속 실패한다. 둘 가운데 하나를 한다.
   - 내 작업 브랜치면 그 커밋을 빼고 `git push --force-with-lease`로 다시 올린다. `main`과 `develop`에는 하지 않는다.
   - 이미 합쳤거나 뺄 수 없으면, 검사 기록에 나온 `Fingerprint` 한 줄을 저장소 맨 위의 `.gitleaksignore`에 적는다. 폐기했다는 것을 PR에 적는다.

**키가 아닌데 걸렸으면** `.gitleaks.toml`의 `allowlists`에 까닭과 함께 그 값만 적는다. 규칙을 지우거나 폴더를 통째로 빼지 않는다. 두 저장소의 파일을 똑같이 고친다.

올리기 전에 PC에서 보려면 커밋한 뒤 저장소 맨 위에서 실행한다. Git Bash에서는 앞에 `MSYS_NO_PATHCONV=1`을 붙인다.

```bash
docker run --rm -v "${PWD}:/repo" -w /repo ghcr.io/gitleaks/gitleaks:v8.30.1 git . --redact -v
```

**AWS는 오래 쓰는 액세스 키를 만들지 않는다** [제안]. EC2는 IAM 역할을, GitHub Actions는 OIDC를 쓴다.

## 앞에 CloudFront를 둘 때

CloudFront가 https로 받아 Caddy에 http로 넘긴다. Caddy가 원래 방식과 사용자의 IP를 알아야 로그인하고 돌아올 주소, 쿠키의 `Secure`, 접속 기록이 맞는다. PC에서는 CloudFront를 흉내 내어 확인했고(`smoke.sh`, `access-log-test.sh`), 진짜 CloudFront로는 2027-01-02에 화면, `/works`, `/actuator/health`, 쿠키의 `Secure`, 접속 기록의 IP가 맞고 로그인하고 돌아오는 것을 봤다 (#72).

**서버의 `.env`**

```bash
SITE_ADDRESS=http://<CloudFront 주소>       # https로 적거나 http://를 빼면 Caddy가 인증서를 받으려 한다
VITE_SITE_URL=https://<CloudFront 주소>
WEB_BIND=0.0.0.0
TRUSTED_PROXIES=<CloudFront가 들어오는 IP 범위>
```

- `TRUSTED_PROXIES`에 적은 곳에서 온 요청은 IP와 https라는 말을 그대로 믿는다. `0.0.0.0/0`을 적지 않는다. 누구나 IP를 지어낼 수 있다.
- 무엇을 적을지는 CloudFront가 EC2에 이어지는 길에 따라 다르다.

  | 길 | `TRUSTED_PROXIES` | 상태 |
  | --- | --- | --- |
  | EC2의 퍼블릭 DNS | AWS가 공개하는 CloudFront의 IP 범위. 아래 명령으로 만든다. 50개가 넘고 바뀔 수 있다 | 지금 이것을 쓴다 |
  | VPC 오리진 | EC2가 있는 서브넷의 범위 [제안]. 그 서브넷에 만들어진 CloudFront의 네트워크 카드로 들어올 것으로 보는데, 문서에 분명하지 않아 접속 기록에서 확인한다 | 만들 권한(`cloudfront:CreateVpcOrigin`)이 없어 요청했다 |

  ```bash
  curl -s https://ip-ranges.amazonaws.com/ip-ranges.json | python3 -c "import json,sys; print(' '.join(sorted({p['ip_prefix'] for p in json.load(sys.stdin)['prefixes'] if p['service']=='CLOUDFRONT_ORIGIN_FACING'})))"
  ```

- 퍼블릭 DNS로 이으면 CloudFront와 EC2 사이가 암호화하지 않은 http이고, 다른 사람이 만든 CloudFront도 같은 IP 범위에서 들어온다. VPC 오리진이 더 안전하다. 권한을 받으면 오리진만 바꾸고 주소는 그대로 쓴다.
- **퍼블릭 DNS로 이었으면 EC2를 중지하지 않는다.** 다시 켜면 퍼블릭 DNS가 바뀌어 사이트가 열리지 않는다. 중지했으면 CloudFront의 오리진 도메인을 새 주소로 고친다.
- 보안 그룹은 80을 CloudFront에만 연다. 소스에 접두사 목록 `com.amazonaws.global.cloudfront.origin-facing`을 고른다. 다른 곳에서 바로 들어올 수 있으면 위의 범위 안에서 속일 수 있다.

**CloudFront의 설정**

| 무엇 | 고를 것 | 틀리면 |
| --- | --- | --- |
| 원본 요청 정책 | `AllViewerAndCloudFrontHeaders-2022-06` | `CloudFront-Forwarded-Proto`가 오지 않아 `Secure`가 빠지고 로그인하고 돌아올 주소가 `http`가 된다. `AllViewer`에는 이것이 없다. `AllViewerExceptHostHeader`는 Host가 바뀌어 빈 화면이 나온다 |
| 캐시 정책 | `CachingDisabled` | 남의 답이 보일 수 있다. `/assets/*`만 따로 저장해도 된다 |
| 뷰어 프로토콜 | HTTP를 HTTPS로 보내기 | http로 연 사람의 쿠키에 `Secure`가 붙지 않는다 |
| 메서드 | `GET`부터 `DELETE`까지 모두 | 저장, 수정, 삭제가 막힌다 |
| 오리진 | EC2의 퍼블릭 DNS. 프로토콜은 HTTP만, 포트 80 | HTTPS로 이으면 EC2에 인증서가 없어 열리지 않는다 |
| 요금과 WAF | 종량제, WAF 끄기 | WAF를 켜면 매달 돈이 나간다 |

## 서버에 올리는 순서

2027-01-02에 이 순서로 처음 올렸다 (#72). 돈이 드는 것을 만들기 전에 한 달 비용을 팀에 알리고 동의를 받는다. 이름은 모두 `team-swagger-`로 시작하고 리전은 서울이다. 여러 팀이 한 계정을 쓰므로 다른 이름은 건드리지 않는다.

1. **보안 그룹 두 개를 만든다.** 22(SSH)와 `0.0.0.0/0`은 인바운드에 넣지 않는다.

   | 이름 | 인바운드 |
   | --- | --- |
   | `team-swagger-web-sg` | HTTP 80, 소스는 `com.amazonaws.global.cloudfront.origin-facing` |
   | `team-swagger-db-sg` | PostgreSQL 5432, 소스는 `team-swagger-web-sg` |

2. **EC2를 만든다** (`team-swagger-web`).

   | 칸 | 고를 것 |
   | --- | --- |
   | 이미지, 아키텍처 | Amazon Linux 2023, **64비트(Arm)**. x86이면 `t4g`를 고를 수 없다 |
   | 유형 | `t4g.medium` (4GB) |
   | 키 페어 | 없이 진행. 들어갈 때는 Session Manager를 쓴다 |
   | 네트워크 | 퍼블릭 IP 자동 할당을 켜고, `team-swagger-web-sg`만 고른다 |
   | 디스크 | 30GB gp3, 암호화(`aws/ebs`) |
   | IAM 인스턴스 프로파일 | `student-ec2-role`. 없으면 Session Manager로 들어갈 수 없다 |
   | 종료 방지, 크레딧 사양 | 활성화, 표준 |
   | 사용자 데이터 | `infra/server-setup.sh`의 내용을 통째로. **Amazon Linux 2023에는 Docker Compose가 없다** |

   켜지면 [연결] > [Session Manager]로 들어가 준비됐는지 본다. Compose의 버전과 2GB 스왑이 나와야 한다. 나오지 않으면 `sudo tail -n 40 /var/log/cloud-init-output.log`를 본다.

   ```bash
   sudo docker compose version && free -h
   ```

3. **RDS를 만든다** (`team-swagger-db`).

   | 칸 | 고를 것 |
   | --- | --- |
   | 엔진, 크기 | PostgreSQL 18, `db.t4g.micro`, 단일 AZ, gp3 20GB, 자동 조정 끄기 |
   | 마스터 사용자, 비밀번호 | `rethere`, **자체 관리**. Secrets Manager가 관리하게 하면 기본으로 7일마다 비밀번호가 바뀌어 서버가 DB에 들어가지 못한다 |
   | 네트워크 | 퍼블릭 액세스 **아니요**, `team-swagger-db-sg`만 |
   | 추가 구성 | 초기 데이터베이스 이름 `rethere`(비우면 DB가 없어 켜지지 않는다), 백업 7일, 삭제 방지 켜기 |

4. **CloudFront를 만들어 주소를 받는다.** 위의 "앞에 CloudFront를 둘 때"를 본다. 길이 이어지는지 앱보다 먼저 보려면 시험용 화면을 띄우고 CloudFront 주소를 연다. 본 뒤에는 지운다.

   ```bash
   sudo docker run -d --name hello -p 80:80 caddy:2.11.9-alpine
   sudo docker rm -f hello
   ```

   앱을 켠 뒤에도 시험용 화면이 나오면 브라우저가 기억한 것이다. `Ctrl+Shift+R`로 새로 연다.

   도메인을 사서 CloudFront 없이 바로 열면 80과 443을 모두에게 열고, 도메인이 서버를 가리키게 한다. 그래야 인증서를 받을 수 있다. 이 길은 해 보지 않았다.

5. **서버에서 코드를 받고 `.env`를 만든다.** 운영은 `main`이 기준이다 ([docs/16](../docs/16-Git협업규칙.md) 7장). 처음에는 `main`이 뼈대뿐이라 `develop`으로 켰다.

   ```bash
   sudo -i
   dnf install -y nano
   git clone --branch develop https://github.com/U-SWAGGER/rethere-app.git /opt/rethere
   cd /opt/rethere
   touch .env && chmod 600 .env      # 만든 사람만 읽는다
   nano .env                         # 위의 "환경 변수"와 "앞에 CloudFront를 둘 때"의 값
   ```

   켜기 전에 DB에 들어가지는지 본다. 비밀번호는 화면에 나오지 않는다.

   ```bash
   DB=$(grep ^SPRING_DATASOURCE_URL= .env | sed 's#.*//##; s#:5432.*##')
   PGPASSWORD=$(grep ^POSTGRES_PASSWORD= .env | cut -d= -f2-) docker run --rm -e PGPASSWORD postgres:18-alpine \
     psql "host=$DB user=rethere dbname=rethere sslmode=require" -c "select 1 as ok"
   ```

6. **켠다.** `--profile local-db`를 붙이지 않는다.

   ```bash
   docker compose --env-file .env -f infra/compose.deploy.yaml up -d --build --wait
   ```

   백엔드가 `unhealthy`로 꺼지면 까닭은 로그의 `message` **맨 뒤**에 있다. 앞부분만 보면 `entityManagerFactory` 같은 말만 나온다. 처음에는 `password authentication failed`였다.

   ```bash
   docker logs rethere-deploy-backend-1 2>&1 | grep 'Exception encountered' | tail -n 1 \
     | python3 -c "import json,sys; print(json.loads(sys.stdin.read())['message'][-900:])"
   ```

7. 접속 기록을 본다. 따로 켤 것은 없고 석 달이 지나면 지워진다 ([docs/22](../docs/22-메트릭과로그.md) 5장). **`client_ip`가 내 진짜 IP인지 확인한다.** `10.`, `172.`, `192.168.`로 시작하면 사용자가 아니라 앞단의 IP다. 서브넷의 것이 맞는지 보고, 그 IP가 들어가는 범위를 `TRUSTED_PROXIES`에 적고 `up -d`를 다시 한다.

   ```bash
   docker compose --env-file .env -f infra/compose.deploy.yaml exec web tail -n 3 /var/log/caddy/access.log
   ```

8. https 주소에서 화면, `/works` 새로고침, `/actuator/health`를 본다. 브라우저의 개발자 도구에서 `XSRF-TOKEN` 쿠키에 `Secure`가 있는지 본다. DB에 밖에서 접속되지 않는 것도 본다.

## 새 버전 올리기와 되돌리기

저장소에 병합해도 서버는 저절로 바뀌지 않는다. 자동 배포는 #248에서 만든다. 그전까지는 `develop`의 CI가 통과한 것을 모아서 손으로 올린다. 서버에 Session Manager로 들어가 `sudo -i`를 하고 `/opt/rethere`에서 한다.

**올리기.** 1번은 이미지를 만들기 전에 한다. 만든 뒤에 하면 되돌릴 것이 새 버전으로 덮인다.

```bash
# 1. 지금 버전을 보관한다
docker tag rethere-deploy-backend:latest rethere-deploy-backend:prev
docker tag rethere-deploy-web:latest rethere-deploy-web:prev

# 2. 새 코드를 받아 이미지를 만든다. 이때는 사이트가 켜져 있다
git log -1 --oneline
git pull --ff-only
docker compose --env-file .env -f infra/compose.deploy.yaml build

# 3. 바꾼다. 여기서 잠깐 끊긴다
docker compose --env-file .env -f infra/compose.deploy.yaml up -d --wait
```

- 바뀐 것만 새로 켜진다. 화면만 바뀌면 백엔드는 그대로다. **백엔드가 바뀌면 로그인한 사람이 모두 로그아웃된다.** 로그인 정보가 백엔드의 메모리에 있다.
- 새 `V….sql`이 있으면 켜질 때 DB의 표도 바뀐다. 올리기 전에 `git fetch && git diff --stat HEAD..origin/develop -- backend/src/main/resources/db`로 보고, 있으면 RDS에서 스냅샷을 먼저 찍는다.

**되돌리기.** 보관한 이미지를 쓰므로 다시 만들지 않는다.

```bash
docker tag rethere-deploy-backend:prev rethere-deploy-backend:latest
docker tag rethere-deploy-web:prev rethere-deploy-web:latest
docker compose --env-file .env -f infra/compose.deploy.yaml up -d --wait
```

- 코드는 새것이고 켜진 것만 옛것이다. 이 상태에서 `build`를 하면 다시 새 버전이 된다.
- **DB는 되돌아가지 않는다.** 표가 바뀐 버전에서 되돌리는 것은 해 보지 않았다. 그때는 옛 코드가 새 표에서 켜지는지부터 본다.

2027-01-02에 화면만 바뀐 버전으로 올리고, 되돌리고, 다시 올려 봤다 (#51). 세 번 모두 6초쯤 걸렸다. 켜 둔 채로 화면의 이미지를 만든 뒤에도 메모리가 2.6GB 남았다. 백엔드까지 함께 만드는 것은 아직 해 보지 않았다. PC에서 재니 두 이미지를 만드는 데 최대 3.0GB를 썼고 백엔드가 0.6GB쯤 쓰므로, 4GB 서버에서는 스왑 2GB까지 쓸 수 있다.

## 서버에서 지우면 안 되는 것

인증서와 키는 `caddy_data` 볼륨에 있고 Caddy가 스스로 갱신한다. **서버에서는 `down -v`를 하지 않는다. 올린 사진이 모두 사라지고 되돌릴 수 없다.** 인증서도 다시 받아야 하는데, 자주 받으면 발급이 한동안 막힌다.

접속 기록(`web_logs` 볼륨)도 `down -v`를 하면 사라진다. 전체 IP가 있으므로 다른 컨테이너에 연결하지 않고 백업에서 뺀다. web의 상태가 `unhealthy`이면 `logs web`에서 `access-log`를 본다. 지우는 일이 멈춘 것일 수 있다.

사진은 그 서버의 디스크에만 있다. 서버를 지우거나 바꾸면 함께 사라지니 먼저 옮긴다. S3로 바꾸는 것과 이미 올린 사진을 옮기는 것은 #52에서 따로 한다.

## 카카오 로그인

카카오 콘솔의 리다이렉트 URI에 여는 주소마다 등록하고, `.env`에 키 두 개를 적는다.

| 여는 곳 | 등록할 주소 |
| --- | --- |
| 배포용 구성을 PC에서 | `http://localhost/api/login/callback/kakao` |
| 서버 | `https://<도메인>/api/login/callback/kakao` |

네이버와 구글도 같다. 끝의 `kakao`를 `naver`, `google`로 바꿔 각 회사의 콘솔에 등록한다.

배포용 구성을 PC에서 켠 `http://localhost`에서 카카오, 네이버, 구글 로그인이 모두 되는 것을 확인했다(2026-12-28). 서버 주소는 2027-01-02에 세 콘솔에 더했고, 로그인한 뒤 새로고침해도 그대로인 것을 봤다. 주소가 바뀌면 다시 더한다. 전에 등록한 주소는 지우지 않는다.

탈퇴할 때 카카오와의 연결을 끊으려면 `.env`에 `KAKAO_ADMIN_KEY`도 적는다. 이 키로 누구의 연결이든 끊을 수 있으니 서버에만 둔다. **진짜 키로는 아직 확인하지 않았다.**

이용자가 카카오에서 직접 연결을 끊은 것을 알려면 서버 주소가 생긴 뒤 카카오 콘솔의 [웹훅] > [연결 해제 웹훅]에 아래처럼 등록한다. 카카오는 https 주소만 부른다.

- 주소: `https://<도메인>/api/kakao/unlinked`
- 메서드: `POST`. GET은 회원 번호가 주소에 남아서 받지 않는다
- `KAKAO_ADMIN_KEY`에는 카카오의 **대표 어드민 키**를 적는다. 웹훅은 이 키로 확인하므로 다른 어드민 키를 적으면 모두 401이 된다

등록한 뒤 시험용 계정으로 카카오에서 연결을 끊고 두 가지를 본다. 우리 화면의 로그인이 풀리는지, 다시 로그인했을 때 리뷰와 여행이 그대로인지다. 다시 연결해도 카카오의 회원 번호가 같은지는 문서에 없다. **아직 확인하지 않았다.**

주소를 등록하지 않으면 이렇게 보인다.

| 회사 | 보이는 것 |
| --- | --- |
| 카카오 | 로그인 화면은 나오고, 로그인한 뒤에 `KOE006` |
| 네이버 | 로그인 화면 대신 "서비스 설정에 오류가 있어 로그인할 수 없습니다" |
| 구글 | 로그인 화면 대신 `400 redirect_uri_mismatch` |

## 카카오톡 공유

로그인과 같은 카카오 앱을 쓴다. 콘솔에 두 가지를 등록하고, `.env`에 `VITE_KAKAO_JAVASCRIPT_KEY`를 적는다. 진짜 키로 메시지가 가는 것은 확인했다(2026-12-28). 배포용 구성을 PC에서 켠 `http://localhost`에서도 정산 메시지를 보내 글, 금액, 줄바꿈이 그대로 온 것을 봤다. 메시지의 단추로 우리 화면이 열리는 것은 배포한 뒤에 확인한다.

| 등록할 곳 | 등록할 것 |
| --- | --- |
| [앱] > [플랫폼 키] > [JavaScript 키]의 JavaScript SDK 도메인 | 여는 주소마다. 등록하지 않은 주소에서는 공유가 거절된다 |
| [앱] > [제품 링크 관리] > [웹 도메인] | 배포한 주소(`https://<도메인>`). 등록하지 않은 주소의 링크는 열리지 않거나 등록한 다른 주소로 바뀐다 |

여는 주소는 개발할 때 `http://localhost:5173`, 배포용 구성을 PC에서 켤 때 `http://localhost`, 서버는 `https://<도메인>`이다.

PC 카카오톡에서는 메시지에 단추 대신 "모바일에서 확인해 주세요."가 나온다. 단추는 휴대폰에서 본다.

**localhost는 [제품 링크 관리]에 등록할 수 없다** ([카카오 데브톡의 2026-12-23 답변](https://devtalk.kakao.com/t/topic/153807)). 그래서 개발할 때는 메시지를 보내는 것까지만 되고, 메시지의 단추는 초대 화면을 열지 못한다. 수락하는 화면은 초대 링크를 복사해 브라우저에 붙여 넣어 본다. 메시지 아래의 앱 이름을 누르면 나오는 "카카오톡 공유 메시지 받기"는 카카오톡의 수신 설정이고 우리 화면이 아니다.
