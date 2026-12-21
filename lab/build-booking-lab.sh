#!/usr/bin/env bash
# booking-lab 실험용 Git 저장소를 만든다. 제품(MergeGuard) 이력과 분리된 새 저장소다.
# 커밋 작성자와 날짜를 고정하므로 어느 PC에서 만들어도 커밋 ID가 같다.
#
# 사용법: lab/build-booking-lab.sh <새 저장소 경로>
#   예)   lab/build-booking-lab.sh ../MergeGuard-lab/booking-lab
# 경로가 이미 있으면 아무것도 바꾸지 않고 종료한다.
set -euo pipefail

if [ $# -ne 1 ]; then
  echo "사용법: $0 <새 저장소 경로>" >&2
  exit 2
fi
SRC="$(cd "$(dirname "$0")/booking-lab-src" && pwd)"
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

at "2026-12-18T10:00:00+0900"; overlay 00-base; commit "실습실 예약 공통 구조, 내장 DB, 관측 API"

# A: 기존 예약 종료 연장. DB의 종료 시각을 직접 고친다.
git switch -q -c feature/extend main
at "2026-12-18T11:00:00+0900"; overlay 10-extend; commit "기존 예약 종료 연장 (ExtensionService)"

# B: 신규 예약 접수. 방별 예약표를 메모리에 두고 초기화 때만 DB에서 읽는다.
git switch -q -c feature/book main
at "2026-12-18T11:30:00+0900"; overlay 20-book; commit "신규 예약 접수 (ReservationService, 메모리 예약표)"

# 정상 대조용 B: 접수 때마다 DB를 읽는다. feature/extend와 합쳐도 기능 충돌이 없다.
git switch -q -c feature/book-db-check main
at "2026-12-18T11:40:00+0900"; overlay 21-book-db-check; commit "신규 예약 접수 (ReservationService, DB 조회)"

# 수정 브랜치: 두 기능을 실제로 병합한 뒤(자동 병합 성공) 겹침 검사를 DB 기준으로 바꾼다.
git switch -q -c fix/book-checks-db main
at "2026-12-18T13:00:00+0900"; git merge -q --no-ff -m "Merge branch 'feature/extend'" feature/extend
at "2026-12-18T13:01:00+0900"; git merge -q --no-ff -m "Merge branch 'feature/book'" feature/book
at "2026-12-18T14:00:00+0900"; overlay 30-fix; git rm -q src/main/java/lab/booking/RoomSchedule.java
commit "신규 예약 겹침 검사를 DB의 현재 예약으로 (연장된 종료 시각 반영)"

git switch -q main
echo
git log --all --graph --format='%h %d %s'
