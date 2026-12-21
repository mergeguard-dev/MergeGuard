#!/usr/bin/env bash
# 공개 전에 이력 전체에서 개인 PC 계정 이름을 지운 사본을 만든다. 원격에는 아무것도 올리지 않는다.
#
#   tools/publish/rewrite-history.sh <계정 이름> <결과 폴더> [--author-email <새 메일>]
#   예) tools/publish/rewrite-history.sh myaccount ~/mg-public --author-email 12345+me@users.noreply.github.com
#
# 하는 일
#   1. 원격 저장소 전체를 <결과 폴더>/backup.git 으로 받아 둔다(되돌릴 때 쓴다).
#   2. <결과 폴더>/clean.git 에서 모든 커밋의 파일 내용과 커밋 메시지 속
#      /Users/<계정 이름> → /Users/USER, 남은 <계정 이름> → USER 로 바꾼다.
#   3. --author-email 을 주면 커밋 작성자 메일을 그 주소로 바꾼다(공개 저장소에서는 작성자 메일이 보인다).
#   4. 바꾼 결과를 검사한다: 계정 이름 0건, 맨 끝 커밋의 파일 내용이 바꾸기 전과 같은지.
# 하지 않는 일
#   GitHub 저장소 바꾸기. 검사 결과를 사람이 본 뒤 docs/PUBLISHING.md 순서대로 따로 한다.
# 필요한 것: git, perl (둘 다 macOS와 Linux에 기본으로 있다)
set -euo pipefail
ACCOUNT="${1:?계정 이름}"; OUT="${2:?결과 폴더}"; shift 2
EMAIL=""
while [ $# -gt 0 ]; do
  case "$1" in
    --author-email) EMAIL="${2:?--author-email 뒤에 메일 주소}"; shift 2 ;;
    *) echo "모르는 옵션: $1" >&2; exit 64 ;;
  esac
done
case "$ACCOUNT" in *[!A-Za-z0-9._-]*|'') echo "계정 이름이 이상합니다" >&2; exit 64 ;; esac
[ "${#ACCOUNT}" -ge 4 ] || { echo "계정 이름이 너무 짧아 다른 글자까지 바뀔 수 있습니다(4자 이상)" >&2; exit 64; }
REMOTE="${MERGEGUARD_REMOTE:-$(git -C "$(dirname "$0")" remote get-url origin)}"
[ ! -e "$OUT" ] || { echo "이미 있습니다: $OUT (기존 결과 보존을 위해 중단)" >&2; exit 1; }
mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"

echo "1/4 원격 전체를 받아 둡니다: $REMOTE" >&2
git clone -q --mirror "$REMOTE" "$OUT/backup.git"
git clone -q --mirror "$OUT/backup.git" "$OUT/clean.git"
cd "$OUT/clean.git"
# PR 참조(refs/pull/*)는 새 저장소로 가져가지 않는다.
git for-each-ref --format='%(refname)' refs/pull | while read -r r; do git update-ref -d "$r"; done

echo "2/4, 3/4 이력 전체에서 계정 이름을 바꿉니다(커밋마다 파일을 풀어 고치므로 몇 분 걸립니다)" >&2
export MG_ACCOUNT="$ACCOUNT" MG_EMAIL="$EMAIL"
export MG_PL="$OUT/replace.pl"
cat > "$MG_PL" <<'PL'
s{/Users/\Q$ENV{MG_ACCOUNT}\E}{/Users/USER}g; s{\Q$ENV{MG_ACCOUNT}\E}{USER}g;
PL
TREE='grep -rlI --null -- "$MG_ACCOUNT" . 2>/dev/null | xargs -0 perl -pi "$MG_PL" || true'
MSGF='perl -p "$MG_PL"'
# 사람이 쓴 커밋의 메일만 바꾼다. noreply 주소(자동 병합)는 그대로 둔다.
ENVF='if [ -n "$MG_EMAIL" ]; then
  case "$GIT_AUTHOR_EMAIL" in *noreply*) ;; *) export GIT_AUTHOR_EMAIL="$MG_EMAIL" ;; esac
  case "$GIT_COMMITTER_EMAIL" in *noreply*) ;; *) export GIT_COMMITTER_EMAIL="$MG_EMAIL" ;; esac
fi'
WORK="$(mktemp -d)"
FILTER_BRANCH_SQUELCH_WARNING=1 git filter-branch -f -d "$WORK/fb" \
  --tree-filter "$TREE" --msg-filter "$MSGF" --env-filter "$ENVF" --tag-name-filter cat -- --all >&2
rm -rf "$WORK"
git for-each-ref --format='%(refname)' refs/original | while read -r r; do git update-ref -d "$r"; done
git reflog expire --expire=now --all; git gc -q --prune=now

echo "4/4 결과를 검사합니다" >&2
fail=0
HITS="$({ git grep -lI -e "$ACCOUNT" $(git for-each-ref --format='%(refname)' refs/heads refs/tags) 2>/dev/null || true; } | wc -l | tr -d ' ')"
OLD="$(git log --all --oneline -S"$ACCOUNT" | wc -l | tr -d ' ')"
MSG="$(git log --all --format='%B' | grep -c -- "$ACCOUNT" || true)"
echo "브랜치와 태그 끝의 파일: ${HITS}곳, 계정 이름을 넣거나 뺀 커밋: ${OLD}개, 커밋 메시지: ${MSG}줄"
[ "$HITS" = 0 ] && [ "$OLD" = 0 ] && [ "$MSG" = 0 ] || fail=1
if [ -n "$EMAIL" ]; then
  LEFT="$(git log --all --format='%ae%n%ce' | sort -u | { grep -vxF "$EMAIL" || true; } | { grep -v 'noreply' || true; })"
  [ -z "$LEFT" ] || { echo "남은 작성자 메일:"; echo "$LEFT"; fail=1; }
fi
# 계정 이름이 이미 지워진 main 이라면 파일 내용은 바꾸기 전과 같아야 한다.
B="$(git -C "$OUT/backup.git" rev-parse 'refs/heads/main^{tree}')"; C="$(git rev-parse 'refs/heads/main^{tree}')"
if [ "$B" = "$C" ]; then echo "main 의 파일 내용: 바꾸기 전과 같음"; else
  echo "main 의 파일 내용이 달라졌습니다. main 에 계정 이름이 남아 있었다는 뜻입니다. 차이를 확인하세요:"
  git --git-dir="$OUT/clean.git" diff --stat "$B" "$C" 2>/dev/null | tail -5 || echo "  (backup.git 과 비교: git diff $B $C)"
fi
echo "커밋 수: 전 $(git -C "$OUT/backup.git" rev-list --count --branches) → 후 $(git rev-list --count --branches)"
echo "브랜치 $(git for-each-ref refs/heads | wc -l | tr -d ' ')개, 태그 $(git for-each-ref refs/tags | wc -l | tr -d ' ')개"
if [ "$fail" = 0 ]; then echo "검사 통과. 결과: $OUT/clean.git (아직 어디에도 올리지 않았습니다)"; else echo "검사 실패. 올리지 마세요."; fi
exit $fail
