#!/usr/bin/env bash
# notice-lab 실험용 Git 저장소를 만든다. 제품(MergeGuard) 이력과 분리된 새 저장소다.
# 커밋 작성자와 날짜를 고정하므로 어느 PC에서 만들어도 커밋 ID가 같다.
#
# 사용법: lab/build-notice-lab.sh <새 저장소 경로>
#   예)   lab/build-notice-lab.sh ../MergeGuard-lab/notice-lab
# 경로가 이미 있으면 아무것도 바꾸지 않고 종료한다.
set -euo pipefail

if [ $# -ne 1 ]; then
  echo "사용법: $0 <새 저장소 경로>" >&2
  exit 2
fi
SRC="$(cd "$(dirname "$0")/notice-lab-src" && pwd)"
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

at "2026-12-18T10:00:00+0900"; overlay 00-base;   commit "공지 발행 공통 구조, 모의 발송기, 관측 API"

git switch -q -c feature/department main
at "2026-12-18T11:00:00+0900"; overlay 10-department; commit "학과 구독자에게 공지 알림 (DepartmentChannel)"

git switch -q -c feature/keyword main
at "2026-12-18T11:30:00+0900"; overlay 20-keyword;    commit "키워드 구독자에게 공지 알림 (KeywordChannel)"

# 수정 브랜치: 두 기능을 실제로 병합한 뒤(자동 병합 성공) 중복 제거를 커밋한다.
git switch -q -c fix/dedupe-recipients main
at "2026-12-18T13:00:00+0900"; git merge -q --no-ff -m "Merge branch 'feature/department'" feature/department
at "2026-12-18T13:01:00+0900"; git merge --no-ff -m "Merge branch 'feature/keyword'" feature/keyword
at "2026-12-18T14:00:00+0900"; overlay 30-fix; commit "수신자를 모아 학생마다 한 번만 발송"

# 구분 검증용: 같은 줄을 서로 다르게 고친 두 브랜치(텍스트 충돌)
git switch -q -c demo/department-audit feature/department
at "2026-12-18T15:00:00+0900"; overlay 40-department-audit; commit "발송 줄에 감사 로그 표시"
git switch -q -c demo/keyword-strip feature/keyword
at "2026-12-18T15:10:00+0900"; overlay 41-keyword-audit;    commit "학생 ID 앞뒤 공백 제거"

# 구분 검증용: 컴파일되지 않는 키워드 브랜치(빌드 실패)
git switch -q -c demo/keyword-broken main
at "2026-12-18T15:20:00+0900"; overlay 20-keyword; overlay 50-keyword-broken; commit "키워드 알림 (컴파일 오류 포함)"

git switch -q main
echo
git log --all --graph --format='%h %d %s'
