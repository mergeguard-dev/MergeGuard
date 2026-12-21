#!/usr/bin/env bash
# stockroom 예제를 Maven 여러 모듈 저장소 꼴로 만든다. 코드와 브랜치, 커밋 순서는 lab/build-stockroom-lab.sh와 같다.
#   - 맨 위 pom.xml은 모듈만 묶는다(packaging pom). Maven Wrapper는 두지 않는다(이 PC의 mvn으로 빌드되는 경로를 본다).
#   - app/   : Spring Boot 앱. stockroom-src의 src가 app/src로 들어간다.
#   - common/: 앱이 쓰는 작은 라이브러리. 빌드하면 jar가 하나 더 생겨서, 실행 jar를 고르는 일을 함께 확인한다.
# 연결 파일은 기능 표시 경로만 app/ 아래로 바뀐다: lab/stockroom-maven/adapter.json
#
# 사용법: lab/build-stockroom-maven-lab.sh <새 저장소 경로>
set -euo pipefail

if [ $# -ne 1 ]; then
  echo "사용법: $0 <새 저장소 경로>" >&2
  exit 2
fi
HERE="$(cd "$(dirname "$0")" && pwd)"
SRC="$HERE/stockroom-src"
POMS="$HERE/stockroom-maven"
TARGET="$1"
if [ -e "$TARGET" ]; then
  echo "이미 있음: $TARGET (기존 작업 보존을 위해 중단)" >&2
  exit 1
fi

export GIT_AUTHOR_NAME="MergeGuard Lab" GIT_AUTHOR_EMAIL="lab@mergeguard.invalid"
export GIT_COMMITTER_NAME="MergeGuard Lab" GIT_COMMITTER_EMAIL="lab@mergeguard.invalid"
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1

at() { export GIT_AUTHOR_DATE="$1" GIT_COMMITTER_DATE="$1"; }
# 단계의 src만 app/src로 옮겨 붙인다. Gradle 파일은 가져오지 않는다.
overlay() { mkdir -p app; cp -R "$SRC/$1/src" app/; git add -A; }
commit() { git commit -q -m "$1"; }

mkdir -p "$TARGET"
cd "$TARGET"
git init -q -b main .
git config commit.gpgsign false
git config core.autocrlf false

at "2026-12-19T09:00:00+0900"
cp "$POMS/pom.xml" pom.xml
mkdir -p app common/src/main/java/com/example/common
cp "$POMS/app-pom.xml" app/pom.xml
cp "$POMS/common-pom.xml" common/pom.xml
cp "$POMS/Quantities.java" common/src/main/java/com/example/common/Quantities.java
printf 'target/\n' > .gitignore
overlay 00-base; commit "재고와 주문"

git switch -q -c feature/cancel-order main
at "2026-12-19T09:10:00+0900"; overlay 10-cancel; commit "주문 취소와 재고 복원"

git switch -q -c feature/deferred-stock main
at "2026-12-19T09:20:00+0900"; overlay 20-deferred; commit "결제 확정 때 재고 차감"

git switch -q main
echo
git log --all --graph --format='%h %d %s'
