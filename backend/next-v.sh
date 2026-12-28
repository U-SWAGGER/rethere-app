#!/usr/bin/env bash
# 최신 develop을 받고, 이 브랜치에서 더한 V 파일을 다음 번호로 바꾼다. 규칙은 docs/16 5장에 있다.
# V 파일을 커밋한 뒤 작업 브랜치에서 실행한다: bash backend/next-v.sh
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

dir=backend/src/main/resources/db/migration
latest=backend/latest-migration.txt
base=origin/develop

stop() { echo "멈춤: $1" >&2; exit 1; }

case "$(git branch --show-current)" in
  "" | main | develop) stop "작업 브랜치에서 실행한다" ;;
esac
[ -z "$(git status --porcelain --untracked-files=no)" ] || stop "고친 것을 먼저 커밋한다"
[ -z "$(git ls-files --others --exclude-standard -- "$dir")" ] || stop "새 V 파일을 먼저 커밋한다"

git fetch -q origin develop
# 이 브랜치에서 더한 파일만 바꾼다. 이미 합친 파일의 번호는 바꾸지 않는다
mine=$(git diff --name-only --diff-filter=A "$base...HEAD" -- "$dir" | sort -V)
[ -n "$mine" ] || stop "이 브랜치에서 더한 V 파일이 없다"

# 번호 파일의 충돌은 아래에서 푼다. 다른 충돌은 남겨 두고 알려준다
git merge -q --no-commit --no-ff "$base" >/dev/null 2>&1 || git rev-parse -q --verify MERGE_HEAD >/dev/null \
  || stop "develop을 받지 못했다. git merge $base 를 직접 해 본다"

next=$(git ls-tree --name-only "$base" "$dir/" | sed -nE 's|.*/V([0-9]+)__.*|\1|p' | sort -n | tail -1)
while IFS= read -r file; do
  next=$((next + 1))
  name=$(basename "$file")
  renamed="V${next}__${name#*__}"
  if [ "$name" != "$renamed" ]; then
    git mv "$file" "$dir/$renamed"
    echo "$name → $renamed"
    git grep -n -w "${name%%__*}" -- backend/src frontend/src docs contracts ":!$dir" \
      | sed "s/^/  옛 번호가 적힌 곳인지 본다: /" | cut -c1-160 || true
  fi
done <<< "$mine"
echo "$renamed" > "$latest"
git add "$latest"

left=$(git diff --name-only --diff-filter=U)
if [ -n "$left" ]; then
  echo "번호는 바꿨다. 아래 충돌을 풀고 커밋한다:"
  echo "$left"
  exit 1
fi
if git diff --cached --quiet && ! git rev-parse -q --verify MERGE_HEAD >/dev/null; then
  echo "이미 맞다: $renamed"
  exit 0
fi
git commit -q -m "chore(db): develop을 받고 V 번호 맞추기 ($renamed)"
echo "커밋했다: $renamed. 시험을 돌리고 푸시한다"
