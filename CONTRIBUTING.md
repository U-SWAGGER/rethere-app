# 함께 개발하는 방법

매일 쓰는 것만 적었다. 릴리스, 긴급 수정, 충돌, 리뷰의 자세한 규칙은 [docs/16](docs/16-Git협업규칙.md)에 있다.

## 순서

1. 이슈를 고른다. 없으면 만든다. 먼저 끝나야 하는 이슈는 본문의 `## 선행`에 `- #번호`로 적고, 없으면 `- 없음`으로 둔다. 다 끝난 이슈는 닫는다. 버그의 심각도와 라벨은 [docs/16](docs/16-Git협업규칙.md) 6장을 본다.
2. `develop`에서 브랜치를 만든다. 이름은 `종류/이슈번호-설명`이다.

   ```bash
   git switch develop
   git pull --ff-only origin develop
   git switch -c feat/34-review-create
   ```

3. 작업하고 올린다.

   ```bash
   git add <변경한 파일>
   git commit -m "feat(review): 리뷰 작성 구현"
   git push -u origin feat/34-review-create
   ```

4. `develop`으로 PR을 보낸다. 다 끝나지 않았으면 Draft로 먼저 올려도 된다.
5. 작성자가 아닌 팀원 **아무나 한 명**이 승인하고 CI가 통과하면 **Squash and merge**로 합친다. 브랜치는 저절로 지워진다.

`main`과 `develop`에는 바로 올릴 수 없다.

## 이름

- 종류: `feat` `fix` `refactor` `docs` `chore` `ci` `infra` `data` `hotfix`
- 커밋: `feat(review): 리뷰 작성 API 구현`
- PR 제목: `[Feat] #34 리뷰 작성`

맞추면 좋은 모양이고, 틀려도 막지 않는다.

## 최신 코드 받기

```bash
git fetch origin
git merge origin/develop
```

rebase와 강제 푸시는 하지 않아도 된다. PR을 합칠 때 커밋이 하나로 모인다.

## 올리기 전에

```bash
cd backend && ./gradlew build        # Docker가 켜져 있어야 한다
cd frontend && npm test && npm run fsd && npm run build
```

- 이슈가 끝나면 PR에 `Closes #34`, 일부만 했으면 `Refs #34`를 적는다.
- 표를 바꾸면 `bash backend/next-v.sh`로 `V` 번호를 맞춘다. `backend/latest-migration.txt`가 충돌하면 한 번 더 실행한다 ([docs/16](docs/16-Git협업규칙.md) 5장).
- `.env`, 키, 개인정보, 공개하지 않는 장소의 위치를 올리지 않는다. 키는 CI의 `secret scan`이 찾는다. 걸리면 커밋을 지우기 전에 [키부터 폐기한다](infra/README.md#키가-올라갔을-때).

## 전에 받아 둔 저장소가 있으면

기본 브랜치가 `main`에서 `develop`으로 바뀌었다. 한 번만 실행한다.

```bash
git fetch origin --prune
git remote set-head origin -a
git switch develop
```
