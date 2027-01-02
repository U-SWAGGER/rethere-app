# Re:There

**Re:There("다시 그곳에")** 는 예전 드라마와 영화의 촬영지를 찾아, 그때의 장면과 지금의 모습을 이어 주는 서비스다. 이 저장소에는 서비스의 코드와 문서를 둔다.

**작품과 장소 찾기, 지도, 여행 일정과 함께 편집, 정산, 방문 리뷰, 여행 기록, 알림, 운영 화면이 있다.** 중간발표(2027-01-14)를 준비하고 있다. 자세한 상태는 [HANDOFF.md](HANDOFF.md)에 있다.

## 구조

| 위치 | 내용 | 지금 |
| --- | --- | --- |
| `backend/` | Spring Boot. Flyway 파일도 여기에 둔다 | 기능이 있음. 정산과 리뷰는 수업의 4계층으로 옮겼고 나머지는 발표 뒤에 옮긴다 ([20](docs/20-이벤트스토밍과백엔드구조.md)) |
| `frontend/` | React + Vite | 사용자 화면은 모두 새 디자인과 FSD 구조로 옮김. 운영 화면은 발표 뒤에 옮긴다 ([23](docs/23-프론트구조.md)) |
| `infra/` | 개발용 DB, 배포용 구성, 모니터링 | 있음. 2027-01-02에 AWS에 처음 올렸다. 자동 배포는 아직 없다 |
| `contracts/` | 초기 데이터를 받는 약속 | `data-v6`까지 받음 |
| `docs/` | 기획과 설계 | 있음 |

## 개발용 DB 켜기

Docker가 필요하다. 저장소 맨 위에서 실행한다. 표와 초기 데이터는 백엔드를 처음 켤 때 들어간다.

```bash
cp .env.example .env      # 비밀번호를 채운다
docker compose --env-file .env -f infra/compose.yaml up -d --wait
docker compose --env-file .env -f infra/compose.yaml down      # 끄기. 데이터는 남는다
```

## 백엔드 켜기

Java 21이 필요하다. 개발용 DB를 먼저 켠다. DB 이름과 비밀번호는 저장소 맨 위의 `.env`에서 읽는다.

```bash
cd backend
./gradlew bootRun      # http://localhost:8080/actuator/health 에 "status":"UP"이 보이면 켜진 것이다
./gradlew test         # 시험. Docker가 켜져 있어야 한다. 개발용 DB는 쓰지 않는다
                       # 메모리가 넉넉하면 -PtestForks=2를 붙인다. 두 개씩 함께 돌아 빨라진다
```

올린 사진은 `backend/.photos/`에 저장된다. 다른 곳에 두려면 `.env`에 `PHOTO_DIR`을 절대 경로로 적는다. Windows에서도 `C:/photos`처럼 `/`로 쓴다. `\`는 읽을 때 사라진다. 저장소 바깥이 안전하다. 상대 경로는 서버를 켠 폴더가 기준이다. `./gradlew bootRun`은 늘 `backend/`이고, IDE나 `java -jar`로 켜면 그때의 실행 폴더다.

## 프론트엔드 켜기

Node.js 24가 필요하다. 작품과 장소는 백엔드에서 받으므로 백엔드를 먼저 켠다. 개발할 때는 `/api`로 가는 요청이 8080으로 넘어간다.

```bash
cd frontend
npm ci
npm run dev            # http://localhost:5173
npm test               # 시험
npm run fsd            # 구조 검사
npm run build          # 타입 검사와 빌드
```

작품과 장소는 키가 없어도 볼 수 있다. 아래는 저장소 맨 위의 `.env`에 키를 적어야 나온다. 키는 팀원에게 받고, 적은 뒤에는 백엔드와 프론트엔드를 다시 켠다.

| 기능 | 적을 것 |
| --- | --- |
| 로그인 | `KAKAO_CLIENT_ID`와 `KAKAO_CLIENT_SECRET`. 네이버와 구글도 같은 모양이다 |
| 지도 | `VITE_NAVER_MAP_CLIENT_ID` |
| 카카오톡으로 보내기 | `VITE_KAKAO_JAVASCRIPT_KEY` |

## 배포할 때와 같은 모양으로 켜기

매일 개발할 때는 필요 없다. 화면과 API를 http://localhost 한 주소에서 켠다. DB도 개발용과 따로다. 방법은 [infra/README.md](infra/README.md)에 있다.

## 문서

번호가 이어지지 않는 것은 데이터 문서가 `rethere-dataset`에 있어서다. 다른 문서에서 말하는 "데이터 저장소"가 그곳이다.

| 문서 | 언제 보나 |
| --- | --- |
| [CONTRIBUTING.md](CONTRIBUTING.md) | **코드를 올리기 전에.** 브랜치, 커밋, PR 순서 |
| [CLAUDE.md](CLAUDE.md) | 시작할 때. 꼭 지킬 규칙. AI 도구도 이 파일을 읽는다 |
| [01 서비스 기획서](docs/01-서비스기획서.md) | 컨셉, 기능 비교, 로드맵, 위험과 정책 |
| [02 팀 검토 질문지](docs/02-팀검토질문지.md) | **기능을 만들기 전에.** 기능마다 팀이 정한 내용 |
| [03 방문 리뷰 양식](docs/03-방문리뷰양식.md) | 리뷰 화면을 만들 때 |
| [04 데이터 구조](docs/04-데이터구조.md) | 표와 규칙 |
| [05 백로그](docs/05-백로그.md) | 만들지 않기로 한 기능 |
| [11 화면 데이터 계약](docs/11-화면데이터계약.md) | API와 화면에 무엇을 내보낼지 |
| [15 개발 환경과 DB 설계](docs/15-개발환경과DB설계.md) | 스택, Flyway, 정할 것, 일 나누기 |
| [16 Git 협업 규칙](docs/16-Git협업규칙.md) | 릴리스, 긴급 수정, 충돌, 리뷰가 막혔을 때 |
| [17 약관 초안](docs/17-약관초안.md) | 약관과 처리방침의 빈칸을 채우거나 글을 고칠 때 |
| [18 지출과 정산 API 계약](docs/18-지출API계약.md) | 지출, 정산, 일행 관리를 만들 때 |
| [19 결정 목록](docs/19-결정목록.md) | 사람이 정해야 할 것을 찾았을 때 |
| [20 이벤트 스토밍과 백엔드 구조](docs/20-이벤트스토밍과백엔드구조.md) | **백엔드를 만들거나 옮기기 전에** |
| [21 테스트 시나리오](docs/21-테스트시나리오.md) | 화면을 손으로 점검할 때 |
| [27 장애 대응과 복구](docs/27-장애대응과복구.md) | **사이트가 열리지 않거나 이상할 때** |
| [22 메트릭과 로그](docs/22-메트릭과로그.md) | **로그를 적거나 메트릭을 더하기 전에** |
| [23 프론트엔드 구조](docs/23-프론트구조.md) | **화면을 만들거나 옮기기 전에** |
| [24 시연 자료](docs/24-시연자료.md) | 시연용 장소, 여행, 리뷰를 준비할 때 |
| [25 이벤트와 지표](docs/25-이벤트와지표.md) | 무엇을 어떻게 셀지 볼 때 |
| [28 시연 체크리스트](docs/28-시연체크리스트.md) | **리허설과 발표를 준비할 때** |
| [contracts](contracts/README.md) | 초기 데이터를 받을 때 |

## 데이터 버전

`data-v6`까지 받았다 (2026-12-29). 작품 209편과 장소 108곳이 있다. 버전은 `contracts/data.lock.json`에, 받는 방법은 [contracts](contracts/README.md)에 있다.
