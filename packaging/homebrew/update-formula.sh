#!/usr/bin/env bash
# 포뮬러의 판과 sha256 을 바꾼다.
#   packaging/homebrew/update-formula.sh <판> <sha256>
#   예) packaging/homebrew/update-formula.sh 0.9.0 "$(cut -d' ' -f1 build/dist/mergeguard-0.9.0.tar.gz.sha256)"
set -euo pipefail
V="${1:?판}"; SHA="${2:?sha256}"
case "$V" in *[!0-9A-Za-z.-]*) echo "판 이름이 이상합니다: $V" >&2; exit 64 ;; esac
case "$SHA" in *[!0-9a-f]*) echo "sha256 이 아닙니다: $SHA" >&2; exit 64 ;; esac
[ "${#SHA}" -eq 64 ] || { echo "sha256 은 64자입니다" >&2; exit 64; }
F="$(dirname "$0")/mergeguard.rb"
perl -pi -e "s{releases/download/v[^/]+/mergeguard-[^\"]+\\.tar\\.gz}{releases/download/v$V/mergeguard-$V.tar.gz}; s{^  sha256 \"[0-9a-f]+\"}{  sha256 \"$SHA\"}" "$F"
grep -nE '^  (url|sha256) ' "$F"
