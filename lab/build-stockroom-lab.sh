#!/usr/bin/env bash
# stockroom 시험용 Git 저장소를 만든다. MergeGuard 코드나 설정이 전혀 없는 평범한 Spring Boot 저장소다.
# "이미 있는 저장소의 두 브랜치를 그대로 점검"하는 경로(코드 추가 없는 연결)를 확인하는 데 쓴다.
# 커밋 작성자와 날짜를 고정하므로 어느 PC에서 만들어도 커밋 ID가 같다.
#
# 사용법: lab/build-stockroom-lab.sh <새 저장소 경로>
#   예)   lab/build-stockroom-lab.sh ../MergeGuard-lab/stockroom
# 경로가 이미 있으면 아무것도 바꾸지 않고 종료한다.
set -euo pipefail

if [ $# -ne 1 ]; then
  echo "사용법: $0 <새 저장소 경로>" >&2
  exit 2
fi
SRC="$(cd "$(dirname "$0")/stockroom-src" && pwd)"
TARGET="$1"
if [ -e "$TARGET" ]; then
  echo "이미 있음: $TARGET (기존 작업 보존을 위해 중단)" >&2
  exit 1
fi

export GIT_AUTHOR_NAME="MergeGuard Lab" GIT_AUTHOR_EMAIL="lab@mergeguard.invalid"
export GIT_COMMITTER_NAME="MergeGuard Lab" GIT_COMMITTER_EMAIL="lab@mergeguard.invalid"
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1

at() { export GIT_AUTHOR_DATE="$1" GIT_COMMITTER_DATE="$1"; }
overlay() { cp -R "$SRC/$1/." .; chmod +x gradlew; git add -A; git update-index --chmod=+x gradlew; }
commit() { git commit -q -m "$1"; }

mkdir -p "$TARGET"
cd "$TARGET"
git init -q -b main .
git config commit.gpgsign false
git config core.autocrlf false

at "2026-12-19T09:00:00+0900"; overlay 00-base; commit "재고와 주문"

git switch -q -c feature/cancel-order main
at "2026-12-19T09:10:00+0900"; overlay 10-cancel; commit "주문 취소와 재고 복원"

git switch -q -c feature/deferred-stock main
at "2026-12-19T09:20:00+0900"; overlay 20-deferred; commit "결제 확정 때 재고 차감"

git switch -q main
echo
git log --all --graph --format='%h %d %s'
