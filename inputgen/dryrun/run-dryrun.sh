#!/bin/sh
# 공개 실험 저장소 notice-lab으로 평가 절차를 시험한다. 보류 평가 자료를 쓰지 않는다.
# 사용: (inputgen 폴더에서) dryrun/run-dryrun.sh ../../MergeGuard-lab/notice-lab [docker|process] [결과 csv]
# 결과 csv를 주지 않으면 실행마다 dryrun/runs-dryrun-<시각>.csv를 새로 만든다(이전 결과에 이어 쓰지 않음).
# 2026-12-18 클라우드 결과는 dryrun/runs-dryrun.csv에 그대로 보관한다.
set -eu
REPO=${1:?실험 저장소 경로}
ISO=${2:-docker}
BIN=build/install/mergeguard-inputs/bin/mergeguard-inputs
CSV=${3:-dryrun/runs-dryrun-$(date +%Y%m%d-%H%M%S).csv}
if [ -e "$CSV" ]; then
  echo "이미 있는 파일이라 이어 쓰지 않는다: $CSV (다른 경로를 세 번째 인자로 주세요)" >&2
  exit 64
fi
head -1 ../records/runs.csv > "$CSV"
echo "결과 csv: $CSV"
COMMON="--domain notice --k 5 --seed 20261218 --isolation $ISO --out dryrun/batches --csv $CSV \
  --prompt dryrun/prompt-notice-dry-01.md --model claude-opus-5-5 --proposal dryrun/ai-notice-dry-01.json"

echo "== dry-01 겹치는 두 기능 (feature/department x feature/keyword)"
$BIN batch --case dry-01 --repo "$REPO" --a feature/department --b feature/keyword $COMMON
echo "== dry-02 빌드 실패 브랜치 (feature/department x demo/keyword-broken)"
$BIN batch --case dry-02 --repo "$REPO" --a feature/department --b demo/keyword-broken $COMMON
echo "== dry-03 텍스트 충돌 (demo/department-audit x demo/keyword-strip)"
$BIN batch --case dry-03 --repo "$REPO" --a demo/department-audit --b demo/keyword-strip $COMMON
echo "== runs.csv 점검"
$BIN check-csv --csv "$CSV" || true
