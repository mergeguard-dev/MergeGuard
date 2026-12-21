#!/usr/bin/env bash
# MergeGuard 설치. 실행 묶음을 풀어 ~/.local/share/mergeguard/<판> 에 두고 ~/.local/bin/mergeguard 를 건다.
#   install.sh                       최신 판을 GitHub Releases에서 받아 설치
#   install.sh --version 0.9.0       그 판을 받아 설치
#   install.sh --from 묶음.tar.gz     이미 받은 묶음으로 설치 (옆에 .sha256 이 있으면 대조한다)
# 바꿀 수 있는 것: MERGEGUARD_PREFIX(설치 폴더), MERGEGUARD_BIN(명령을 걸 폴더), MERGEGUARD_REPO(owner/name)
# 지우려면 설치 폴더(~/.local/share/mergeguard)와 ~/.local/bin/mergeguard 를 지운다. 등록한 프로젝트와 기록은 ~/.mergeguard 에 있다.
set -euo pipefail
REPO="${MERGEGUARD_REPO:-mergeguard-dev/MergeGuard}"
PREFIX="${MERGEGUARD_PREFIX:-$HOME/.local/share/mergeguard}"
BIN="${MERGEGUARD_BIN:-$HOME/.local/bin}"
FROM=""; VERSION=""
while [ $# -gt 0 ]; do
  case "$1" in
    --from) FROM="${2:?--from 뒤에 묶음 파일}"; shift 2 ;;
    --version) VERSION="${2:?--version 뒤에 판}"; VERSION="${VERSION#v}"; shift 2 ;;
    *) sed -n '2,7p' "$0" | sed 's/^# *//'; exit 64 ;;
  esac
done
# 판 이름은 폴더 이름과 받는 주소에 그대로 쓰인다. 숫자.숫자.숫자 꼴(뒤에 -dev.12 같은 꼬리)만 받는다.
# ".." 이나 "." 같은 값이 통과하면 설치 폴더의 바깥을 지우거나 덮어쓸 수 있다.
VERSION_RE='^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z]+(\.[0-9A-Za-z]+)*)?$'
valid_version() { [[ "$1" =~ $VERSION_RE ]]; }
if [ -n "$VERSION" ] && ! valid_version "$VERSION"; then echo "판 이름이 이상합니다: $VERSION (예: 0.9.0)" >&2; exit 64; fi
sha() { if command -v sha256sum >/dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -d' ' -f1; }

TMP="$(mktemp -d)"
cleanup() { rm -rf "${TMP:?}"; }
trap cleanup EXIT
if [ -z "$FROM" ]; then
  if [ -z "$VERSION" ]; then
    # 최신 릴리스 주소는 .../releases/latest 가 .../releases/tag/v<판> 으로 넘겨 준다.
    VERSION="$(curl -fsSLI -o /dev/null -w '%{url_effective}' "https://github.com/$REPO/releases/latest" 2>/dev/null | sed -n 's#.*/tag/v##p' || true)"
    if [ -z "$VERSION" ] && command -v gh >/dev/null; then
      VERSION="$(gh release view -R "$REPO" --json tagName -q .tagName 2>/dev/null | sed 's/^v//')"
    fi
    [ -n "$VERSION" ] || { echo "최신 판을 찾지 못했습니다. --version 으로 판을 적거나 --from 으로 받은 묶음을 주세요" >&2; exit 1; }
    valid_version "$VERSION" || { echo "최신 판의 이름이 이상합니다: $VERSION" >&2; exit 1; }
  fi
  FILE="mergeguard-$VERSION.tar.gz"
  URL="https://github.com/$REPO/releases/download/v$VERSION"
  echo "MergeGuard $VERSION 을 받습니다..." >&2
  if ! { curl -fsSL -o "$TMP/$FILE" "$URL/$FILE" && curl -fsSL -o "$TMP/$FILE.sha256" "$URL/$FILE.sha256"; } 2>/dev/null; then
    # 저장소가 비공개인 동안에는 로그인한 gh 로 받는다.
    { command -v gh >/dev/null && gh release download "v$VERSION" -R "$REPO" -D "$TMP" -p "$FILE" -p "$FILE.sha256" --clobber; } \
      || { echo "받지 못했습니다: $URL/$FILE" >&2; exit 1; }
  fi
  FROM="$TMP/$FILE"
fi
[ -f "$FROM" ] || { echo "묶음 파일이 없습니다: $FROM" >&2; exit 1; }
if [ -f "$FROM.sha256" ]; then
  [ "$(sha "$FROM")" = "$(cut -d' ' -f1 "$FROM.sha256")" ] || { echo "받은 파일이 손상됐습니다(sha256 불일치). 다시 받으세요" >&2; exit 1; }
else
  echo "주의: $FROM.sha256 이 없어 파일을 대조하지 못했습니다" >&2
fi

mkdir -p "$TMP/x" && tar -xzf "$FROM" -C "$TMP/x"
SRC="$(find "$TMP/x" -mindepth 1 -maxdepth 1 -type d -name 'mergeguard-*' | head -1)"
{ [ -x "$SRC/bin/mergeguard" ] && [ -f "$SRC/VERSION" ]; } || { echo "MergeGuard 묶음이 아닙니다: $FROM" >&2; exit 1; }
VERSION="$(tr -d '[:space:]' < "$SRC/VERSION")"
valid_version "$VERSION" || { echo "묶음의 판 이름이 이상합니다: $VERSION. 설치하지 않습니다" >&2; exit 1; }
mkdir -p "$PREFIX" "$BIN"
rm -rf "${PREFIX:?}/${VERSION:?}"
mv "$SRC" "$PREFIX/$VERSION"
ln -sfn "$PREFIX/$VERSION/bin/mergeguard" "$BIN/mergeguard"

echo "설치했습니다: $PREFIX/$VERSION"
case ":$PATH:" in *":$BIN:"*) ;; *) echo "명령을 바로 쓰려면 PATH에 더하세요: export PATH=\"$BIN:\$PATH\"" ;; esac
command -v java >/dev/null || echo "Java 21 이상이 필요합니다 (예: brew install openjdk@21)"
command -v docker >/dev/null || echo "점검에는 Docker가 필요합니다 (Docker Desktop 등)"
echo "시작: mergeguard start   그다음 http://127.0.0.1:8080"
