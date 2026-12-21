#!/usr/bin/env bash
# shop-lab 실험용 Git 저장소를 만든다. 제품(MergeGuard) 이력과 분리된 새 저장소다.
# (직접 등록 예시, docs/QUICKSTART.md) 커밋 작성자와 날짜를 고정하므로 어느 PC에서 만들어도 커밋 ID가 같다.
#
# 사용법: lab/build-shop-lab.sh <새 저장소 경로>
#   예)   lab/build-shop-lab.sh ../MergeGuard-lab/shop-lab
# 경로가 이미 있으면 아무것도 바꾸지 않고 종료한다.
set -euo pipefail

if [ $# -ne 1 ]; then
  echo "사용법: $0 <새 저장소 경로>" >&2
  exit 2
fi
SRC="$(cd "$(dirname "$0")/shop-lab-src" && pwd)"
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

at "2026-12-18T17:00:00+0900"; overlay 00-base; commit "주문 공통 구조와 관측 인터페이스"

git switch -q -c feature/coupon main
at "2026-12-18T17:10:00+0900"; overlay 10-coupon; commit "주문에 쿠폰 사용"

git switch -q -c feature/point main
at "2026-12-18T17:20:00+0900"; overlay 20-point; commit "주문에 포인트 사용"

# 사람이 쓴 수정본: 두 기능을 병합한 뒤 원금 대신 남은 결제 금액과 비교한다.
git switch -q -c fix/remaining-amount main
at "2026-12-18T17:30:00+0900"; git merge -q --no-ff -m "Merge branch 'feature/coupon'" feature/coupon
at "2026-12-18T17:31:00+0900"; git merge -q --no-ff -m "Merge branch 'feature/point'" feature/point
at "2026-12-18T17:40:00+0900"; overlay 30-fix; commit "할인 한도를 남은 결제 금액으로 검사"

git switch -q main
echo
git log --all --graph --format='%h %d %s'
