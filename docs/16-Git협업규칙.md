# Git 협업 규칙

2026-12-25에 정했다. 매일 쓰는 순서는 [CONTRIBUTING.md](../CONTRIBUTING.md)에 있고, 여기에는 자세한 규칙만 적는다.

**한 사람이 없어도 개발이 멈추지 않는 것이 먼저다.** 꼭 지킬 것은 세 가지다: PR로 합치기, 한 명의 승인, CI 통과. 나머지는 상황에 맞게 한다.

## 1. 브랜치

| 브랜치 | 쓰임 | 들어오는 길 |
| --- | --- | --- |
| `main` | 운영에 배포하는 코드 | `develop`의 Release PR, `hotfix` PR |
| `develop` | 기본 브랜치. 매일 여기에 합친다 | 작업 브랜치 PR, 동기화 PR |
| `종류/이슈번호-설명` | 작업할 때 만들고 합치면 지운다 | - |

- 사람별, 화면별, 프론트엔드·백엔드별로 오래 두는 브랜치는 만들지 않는다. `release` 브랜치도 두지 않는다.
- 보통 이슈 하나에 브랜치 하나다. 큰 이슈는 PR을 여러 개로 나누고, 작고 가까운 이슈는 PR 하나로 묶어도 된다. 어느 이슈인지만 PR에 적는다.
- 기능이 다 끝나지 않아도 켜지고 시험이 통과하면 작게 자주 합친다.

## 2. 보호 규칙

GitHub의 `protect-main`, `protect-develop`에 걸려 있다.

| 규칙 | `main` | `develop` |
| --- | --- | --- |
| PR로만 합치기, 승인 1명 | 켬 | 켬 |
| 마지막으로 올린 사람이 아닌 사람의 승인 | 켬 | 끔 |
| 리뷰 대화를 모두 해결 | 켬 | 켬 |
| CI `backend test`, `frontend build` 통과 | 켬 | 켬 |
| 합치기 전에 최신 상태로 맞추기 | 켬 | 끔 |
| 강제 푸시와 삭제 막기 | 켬 | 켬 |
| 합치는 방법 | Merge commit | Squash, Merge commit |

**다섯 명이 모두 관리자지만, 규칙을 끄거나 우회해서 합치지 않는다.** 규칙이 개발을 막으면 끄지 말고 팀에 알린 뒤 규칙을 고친다.

## 3. 리뷰

- 작성자가 아닌 팀원 누구나 승인할 수 있다. 정해진 리뷰어는 없다. 부탁한 사람이 바쁘면 다른 사람이 본다.
- 되도록 그날 본다. API, DB, 보안, 배포는 잘 아는 사람이 보면 좋지만 꼭 그 사람이어야 하는 것은 아니다.
- `develop`은 작성자가 아닌 한 명의 승인이면 된다. 남의 PR에서 충돌을 풀어 올린 사람이 승인해도 된다. 충돌을 푸는 것을 넘어 코드를 고쳤으면 되도록 다른 사람이 본다.
- `main`은 승인한 뒤에 새로 올리면, 마지막으로 올린 사람이 아닌 사람의 승인이 다시 필요할 수 있다.
- 새로 올려도 앞선 승인은 취소되지 않는다.
- 수정을 요청한 사람이 없으면 다른 팀원이 고친 내용을 본다. 그래도 막혀 있으면 관리자가 이유를 적고 그 요청만 해제한다. 승인과 CI는 그대로 필요하다.
- AI 리뷰는 참고한다. 사람의 승인을 대신하지 않는다. AI가 쓴 코드도 올린 사람이 읽고 책임진다.

## 4. 합치는 방법

| PR | 방법 |
| --- | --- |
| 작업 브랜치 → `develop` | Squash |
| `develop` → `main` | Merge commit |
| `hotfix` → `main` | Merge commit |
| `main`의 내용을 `develop`에 맞추기 | Merge commit. **Squash로 하면 다음에도 앞선 것으로 나온다** |

`Closes #번호`는 `develop`에 합쳐질 때 이슈를 닫는다. 한 이슈에 PR이 여러 개면 마지막 PR에만 쓰고, 나머지는 `Refs #번호`로 적는다.

### 합치기 전에 최신 `develop`을 받아야 할 때

평소에는 필요 없다. 아래일 때만 `git merge origin/develop`을 하고 CI를 다시 통과시킨다.

- Flyway, 인증과 권한, 여러 곳이 함께 쓰는 API를 바꿨을 때
- 같은 파일이나 모듈을 고친 다른 PR이 먼저 합쳐졌을 때

합친 뒤 `develop`의 CI가 실패하면 그것부터 고친다. 자주 실패하면 `develop`에도 "최신 상태로 맞추기"를 켜는 것을 의논한다.

### 충돌

작업 브랜치에서 `git merge origin/develop`으로 푼다. 남의 코드를 지우게 되면 쓴 사람에게 묻는다. 쓴 사람이 없으면 PR에 적고 다른 팀원과 함께 본다.

## 5. Flyway

- `V` 번호는 합치기 직전에 정한다. `develop`에 있는 가장 큰 번호의 다음이다. 그 뒤에 다른 `V` 파일이 먼저 합쳐지면 번호를 다시 올린다.
- 이미 합친 것보다 작은 번호를 나중에 넣지 않는다. 이미 적용한 DB에서 서버가 켜지지 않는다.
- 합친 `V` 파일은 고치지 않는다. 새 파일로 고친다.
- `V` 파일이 든 PR은 한 번에 하나씩 합친다. 합치기 전에 팀에 한 줄로 알린다. 번호가 겹쳐도 CI가 PR마다 따로 돌아 미리 알 수 없다.

## 6. 릴리스

1. `develop`에서 `main`으로 `[Release]` PR을 만든다.
2. 시연 흐름을 확인한다. 그동안에도 `develop`에는 계속 합친다. 새로 합친 것은 Release PR에도 들어간다.
3. **마지막 확인을 시작할 때부터 합칠 때까지만** `develop`을 잠깐 멈추자고 알린다. 마지막에 `develop`으로 합친 사람이 아닌 사람이 승인한다.
4. Merge commit으로 합친다. 버전은 나중에 Git 태그와 GitHub Releases로 남긴다.

### `main`을 `develop`에 맞추기

때마다 하지 않고 커밋 관계를 보고 정한다.

```bash
git fetch origin
git log --oneline origin/develop..origin/main
```

| 나온 것 | 할 일 |
| --- | --- |
| 없음 | 없다 |
| Release PR의 merge commit뿐 | 급하지 않다. 다음 Release PR을 합치기 전에 한 번 맞춘다. `main`은 최신 상태여야 합쳐지기 때문이다 |
| `hotfix` | 바로 맞춘다. 안 하면 고친 것이 다음 릴리스와 어긋난다 |

```bash
git switch -c chore/72-sync-main origin/develop
git merge origin/main
git push -u origin chore/72-sync-main      # develop으로 [Sync] PR, Merge commit으로 합친다
```

Release PR의 "Update branch" 단추는 `develop`에 바로 올리려는 것이라 막힌다. 위 방법으로 한다.

### 긴급 수정

운영에 문제가 있을 때만 `main`에서 시작한다.

```bash
git fetch origin
git switch -c hotfix/72-login-error origin/main
```

`main`으로 PR을 보내고, 승인과 CI는 똑같이 받는다. 합친 뒤 위 방법으로 `develop`에 맞춘다. 기본 브랜치가 아닌 `main`에 합치면 `Closes`가 이슈를 닫지 않는다. 동기화 PR에 적거나 직접 닫는다.

## 7. 배포

아직 배포는 없다. 만들 때 아래를 따른다.

| 환경 | 기준 |
| --- | --- |
| 운영 | `main` |
| 개발과 검수 | `develop`. 따로 둘지는 비용을 보고 정한다 |
