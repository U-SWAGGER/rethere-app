# 데이터를 받는 약속

초기 데이터는 데이터 저장소에서 만들어 파일로 받는다. 이 저장소의 CI와 서버는 데이터 저장소에 접근하지 않는다. 여기 있는 파일만으로 개발하고 시험할 수 있어야 한다. 표시가 없는 것은 [제안]이다.

**지금 상태: `data-v6`까지 받았다** (2026-12-29). 새로 조사한 작품 10편의 장소 53곳과 작품과 장소의 연결 62건, 출처 51건을 더했다 (`V40__seed_changes.sql`). 그 전의 `data-v5`는 영진해변의 핀 하나를 촬영한 방사제로 옮겼다 (`V36__seed_changes.sql`). 이 좌표만 [오픈스트리트맵](https://www.openstreetmap.org/copyright)(© OpenStreetMap contributors, [ODbL](https://opendatacommons.org/licenses/odbl/1-0/))의 것이라 화면에 출처를 적는다. 그 전의 `data-v4`는 확인 아이콘을 장소로 옮겨 표의 모양과 `public_view.json`만 바뀌었고, 새로 넣은 데이터는 없다. 그 전의 `data-v3`은 작품 23편의 공개일만 더했다 (`V30__seed_changes.sql`). 처음 받은 것은 `data-v2`이고 (2026-12-27, `V13__seed.sql`) `data-v1`은 받지 않았다. `V1__schema.sql`은 이 저장소에서 만들었다. `schema.draft.sql`에 위치 공개 칸([15 문서](../docs/15-개발환경과DB설계.md) 3장)을 더한 것이고, 초안은 이제 쓰지 않는다.

## 받는 파일

| 받는 파일 | 둘 곳 | 내용 |
| --- | --- | --- |
| `schema.sql` | 두지 않는다. Flyway를 모두 적용한 DB의 표 7개와 같은지 비교만 한다 | 표 7개. 기준은 Flyway다 |
| `seed.sql` | `V1`과 같은 폴더의 `V…__seed.sql`. 번호는 받는 날 `develop`에 있는 가장 큰 `V`의 다음이다 [결정, 2026-12-25] | 화면에 나올 수 있는 데이터만 있다 |
| `changes.sql` | 같은 폴더의 `V…__seed_changes.sql`. 두 번째부터 `seed.sql` 대신 받는다 | 지난번에 준 것과 달라진 것만 있다 |
| `public_view.json` | `contracts/public_view.json` | API가 돌려줘야 하는 값. 규칙은 [11 문서](../docs/11-화면데이터계약.md) |
| `data.lock.json` | `contracts/data.lock.json` | 버전, 파일마다 SHA-256, 표마다 줄 수 |

`data.lock.json`의 `data_version`(예: `data-v1`)과 `dataset_commit`은 넘기는 사람이 적는다. 비어 있으면 받지 않는다. 커밋은 줄이지 않은 40자리로 적는다.

## 받을 때 확인할 것

**파일을 커밋하기 전에 PC에서 1~5를 모두 한다.** 공개 저장소라 한 번 올리면 지워도 이력에 남는다.

1. 세 파일의 SHA-256이 `data.lock.json`과 같다. 이름과 번호를 바꿔도 해시는 같다. 내용은 고치지 않는다. 받은 파일 네 개가 있는 폴더에서, 옮기기 전에 실행한다. 세 줄이 모두 `True`나 `OK`여야 한다.

   ```powershell
   # Windows PowerShell
   $lock = Get-Content data.lock.json -Raw -Encoding utf8 | ConvertFrom-Json
   'schema.sql', 'seed.sql', 'public_view.json' | ForEach-Object { "$_ $((Get-FileHash $_ -Algorithm SHA256).Hash -eq $lock.sha256.$_)" }
   ```

   ```bash
   # Linux, Git Bash. macOS에서는 sha256sum을 shasum -a 256으로 바꾼다
   grep -oE '"[a-z_]+\.(sql|json)": "[0-9a-f]{64}"' data.lock.json | sed -E 's/"(.+)": "(.+)"/\2  \1/' | sha256sum -c
   ```

2. 빈 PostgreSQL에 Flyway로 모든 `V` 파일을 넣고, 표마다 줄 수가 `rows`와 같다. 이미 다른 표가 있는 개발 DB에도 들어간다.
3. 모든 장소에 `location_visibility`가 적혀 있다. 칸이 없거나 비어 있으면 DB가 거절한다.
4. 받은 파일의 시험, 위치 보호 시험, API 응답을 비교하는 시험이 통과한다. 숨긴 장소, 위치를 공개하지 않는 장소의 자세한 주소, 별칭, 장면, 출처가 있으면 실패한다.

   ```bash
   cd backend && ./gradlew test --tests '*ContractFilesTest' --tests '*LocationSafetyTest' --tests '*PublicViewTest'
   ```

5. 시험이 찾지 못하는 것을 사람이 본다: 이름과 안내에 위치를 짐작할 단서가 없는지, 출입이 "불가"인데 `EXACT`인 곳이 의도한 것인지. 잠시 닫은 문화재는 맞는 경우다.
6. API 응답이 `public_view.json`과 같다. `PublicViewTest`가 보고, 다르면 번호와 칸의 이름만 알려준다. 장면의 회차와 좌표, 개방·이용 시간은 아직 API에 없어서 비교하지 않는다.
7. `git diff --cached`에 아래의 받지 않는 것이 없다.

### CI가 확인하는 것과 사람이 확인하는 것

CI의 `backend test`가 PR마다 아래를 본다. 데이터를 아직 받지 않았으면, 받은 파일이 하나도 없고 표 7개가 비어 있어야 통과한다.

| CI | 사람 |
| --- | --- |
| `data.lock.json`, `public_view.json`, `V…__seed.sql`이 모두 있고 `V…__seed.sql`은 하나다. `V…__seed_changes.sql`은 기록의 `changes`와 수와 순서가 같다 | `schema.sql`의 해시와 표의 모양. 저장소에 두지 않아서 CI는 볼 수 없다 |
| 기록의 형식이 맞고, 받은 SQL과 `public_view.json`의 SHA-256이 모두 같다 | 기록에 적은 버전과 커밋이 데이터 저장소의 것과 같은지 |
| Flyway로 들어간 줄 수가 `rows`와 같다. 기록 없이 데이터만 넣으면 실패한다 | 이름과 안내에 위치를 짐작할 단서가 없는지 |
| 위치 보호 시험 | 데이터 저장소에서 검수가 끝났는지 |
| 작품과 장소 API의 응답이 `public_view.json`과 같다 | 장면의 회차와 좌표, 개방·이용 시간 |

**해시가 같다는 것은 파일이 바뀌지 않았다는 뜻일 뿐이다.** 값이 맞는지, 위치를 공개해도 되는지, 검수가 끝났는지는 알려 주지 않는다. CI는 올린 뒤에 돌기 때문에 공개 저장소에 잘못 올리는 것도 막지 못한다. 그래서 커밋하기 전에 PC에서 먼저 확인한다.

## 먼저 만든 표와 부딪히지 않게

- 이미 적용한 번호보다 작은 `V` 파일은 Flyway가 거절한다. `outOfOrder`를 켜거나 합친 파일을 고치지 않고 다음 번호를 쓴다.
- 초기 데이터를 받기 전에 처음 표 7개에 칸을 더하면, 비어 있어도 되거나 기본값이 있어야 한다. `location_visibility`처럼 빠뜨리면 안 되는 값은 일부러 막는다.
- 개발용 작품과 장소는 번호를 적지 않고 넣는다. 백만부터 붙어서 초기 데이터와 겹치지 않는다.

## 받지 않는 것

원본 데이터, 검수와 승인 기록, 원본 연결, 값의 출처, 숨긴 장소, 내부용 `seed.sql`. 필요해 보이면 파일을 복사하지 말고 데이터 저장소에서 장소 번호로 찾는다.

## 다시 받을 때

**달라진 것만 담은 새 `V` 파일을 더한다** [결정, 2026-12-27]. 데이터 저장소의 `export.py --since`가 이 저장소의 파일과 비교해서 만든다.

- 새 줄은 `INSERT`, 바뀐 칸은 `UPDATE`다. **`UPDATE`는 지난번에 준 값이 그대로일 때만 고친다.** 관리자가 고친 값은 덮어쓰지 않고, 관리자가 위치 공개 정도를 바꾼 장소의 칸은 고치지 않는다.
- **이 저장소에서 표 7개의 모양을 바꾸면** 그 `V` 파일의 이름을 데이터 저장소의 `export.py`(`APP_TABLE_CHANGES`)에도 적는다. 그 파일은 SQLite에도 들어가는 문법으로 쓴다. 넣을 데이터가 그대로면 `changes.sql` 없이 나머지 세 파일만 받는다.
- 줄이 없어졌거나 위치 공개 정도가 바뀌면 파일이 나오지 않는다. 지울지 숨길지 사람이 정하고 SQL을 직접 적는다. 그 파일도 `V…__seed_changes.sql`로 두고 해시를 `changes`에 더한다.
- `data.lock.json`과 `public_view.json`은 새로 받은 것으로 바꾼다. `sha256`의 `seed.sql`은 처음 받은 파일의 해시 그대로이고, `changes`에 그 뒤에 받은 파일의 해시가 차례로 있다. `rows`는 모두 넣은 뒤의 줄 수다.

받을 때 확인할 것은 위와 같고 1번의 명령만 다르다. 받은 파일 네 개(`schema.sql`, `changes.sql`, `public_view.json`, `data.lock.json`)가 있는 폴더에서 실행한다.

```powershell
# Windows PowerShell
$lock = Get-Content data.lock.json -Raw -Encoding utf8 | ConvertFrom-Json
'schema.sql', 'public_view.json' | ForEach-Object { "$_ $((Get-FileHash $_ -Algorithm SHA256).Hash -eq $lock.sha256.$_)" }
"changes.sql $((Get-FileHash changes.sql -Algorithm SHA256).Hash -eq @($lock.changes)[-1])"
```

```bash
# Linux, Git Bash. macOS에서는 sha256sum을 shasum -a 256으로 바꾼다
{ grep -oE '"(schema\.sql|public_view\.json)": "[0-9a-f]{64}"' data.lock.json | sed -E 's/"(.+)": "(.+)"/\2  \1/'
  echo "$(grep -oE '^ +"[0-9a-f]{64}"' data.lock.json | tail -1 | tr -d ' "')  changes.sql"; } | sha256sum -c
```

2번은 빈 DB와 함께, 지난번 데이터가 이미 들어 있는 DB에도 넣어 본다. 아래도 지킨다.

- 이미 합친 `V` 파일은 고치지 않는다.
- 장소와 작품의 번호는 바뀌지 않는다. 데이터 저장소가 주는 번호는 백만보다 작고, 서비스가 새로 만드는 번호는 백만부터다. 그래서 둘이 겹치지 않는다.
- 운영을 시작한 뒤에는 바뀔 목록을 관리자가 보고 승인한 것만 반영한다. 이 절차는 아직 없다.
