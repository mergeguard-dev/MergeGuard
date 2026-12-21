#!/usr/bin/env bash
# MergeGuard 설치. 실행 묶음을 풀어 ~/.local/share/mergeguard/<판> 에 두고 ~/.local/bin/mergeguard 를 건다.
#   install.sh                       최신 판을 GitHub Releases에서 받아 설치
#   install.sh --version 0.9.0       그 판을 받아 설치
#   install.sh --from 묶음.tar.gz     이미 받은 묶음으로 설치 (옆에 .sha256 이 있으면 대조한다)
#   install.sh --no-java             Java 21이 없어도 받지 않는다
# Java 21 이상이 없으면 Eclipse Temurin JDK 21(약 200MB)을 설치 폴더 안에 받아 MergeGuard만 쓰게 한다. 이 PC의 다른 Java는 건드리지 않는다.
# 바꿀 수 있는 것: MERGEGUARD_PREFIX(설치 폴더), MERGEGUARD_BIN(명령을 걸 폴더), MERGEGUARD_REPO(owner/name)
# 지우려면 설치 폴더(~/.local/share/mergeguard)와 ~/.local/bin/mergeguard 를 지운다. 등록한 프로젝트와 기록은 ~/.mergeguard 에 있다.
set -euo pipefail
REPO="${MERGEGUARD_REPO:-mergeguard-dev/MergeGuard}"
PREFIX="${MERGEGUARD_PREFIX:-$HOME/.local/share/mergeguard}"
BIN="${MERGEGUARD_BIN:-$HOME/.local/bin}"
FROM=""; VERSION=""; WANT_JAVA=1
while [ $# -gt 0 ]; do
  case "$1" in
    --from) FROM="${2:?--from 뒤에 묶음 파일}"; shift 2 ;;
    --version) VERSION="${2:?--version 뒤에 판}"; VERSION="${VERSION#v}"; shift 2 ;;
    --no-java) WANT_JAVA=""; shift ;;
    *) sed -n '2,9p' "$0" | sed 's/^# *//'; exit 64 ;;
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

# Java 21 이상이 있는지 본다. 없으면 Temurin JDK 21을 설치 폴더에 받는다(관리자 권한 없이, sha256 대조).
java_major() {
  local v
  v="$("$1" -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java\.specification\.version = //p')"
  case "$v" in ''|1.*) v=0 ;; esac
  echo "${v%%.*}"
}
have_java() {
  if command -v java >/dev/null && [ "$(java_major java)" -ge 21 ]; then return 0; fi
  [ -f "$PREFIX/java-home" ] && [ -x "$(cat "$PREFIX/java-home")/bin/java" ] && [ "$(java_major "$(cat "$PREFIX/java-home")/bin/java")" -ge 21 ]
}
fetch_java() {
  local os arch meta pkg link sum file dir home
  case "$(uname -s)" in Darwin) os=mac ;; Linux) os=linux ;; *) return 1 ;; esac
  case "$(uname -m)" in arm64|aarch64) arch=aarch64 ;; x86_64|amd64) arch=x64 ;; *) return 1 ;; esac
  # 출처: Adoptium 공개 API (https://api.adoptium.net). 파일 주소와 sha256을 함께 돌려준다.
  meta="$(curl -fsSL --max-time 30 "https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=$arch&image_type=jdk&os=$os&vendor=eclipse")" || return 1
  pkg="$(printf '%s' "$meta" | tr -d ' \n\r\t' | grep -o '"package":{[^}]*}' | head -1)"
  link="$(printf '%s' "$pkg" | sed -n 's/.*"link":"\([^"]*\)".*/\1/p')"
  sum="$(printf '%s' "$pkg" | sed -n 's/.*"checksum":"\([0-9a-f]\{64\}\)".*/\1/p')"
  case "$link" in https://github.com/adoptium/*) ;; *) return 1 ;; esac
  [ -n "$sum" ] || return 1
  file="$TMP/jdk.tar.gz"
  echo "Java 21이 없어 Eclipse Temurin JDK 21을 받습니다(약 200MB). 이 PC의 다른 Java는 건드리지 않습니다..." >&2
  curl -fsSL -o "$file" "$link" || return 1
  [ "$(sha "$file")" = "$sum" ] || { echo "받은 JDK가 손상됐습니다(sha256 불일치)" >&2; return 1; }
  dir="$PREFIX/jdk-21"
  rm -rf "${dir:?}.new" && mkdir -p "$dir.new" && tar -xzf "$file" -C "$dir.new" || return 1
  rm -rf "${dir:?}" && mv "$dir.new" "$dir"
  home="$(dirname "$(dirname "$(find "$dir" -type f -path '*/bin/java' | head -1)")")"
  { [ -x "$home/bin/java" ] && [ "$(java_major "$home/bin/java")" -ge 21 ]; } || return 1
  printf '%s\n' "$home" > "$PREFIX/java-home"
  echo "Java를 받아 두었습니다: $home" >&2
}
if ! have_java; then
  if [ -n "$WANT_JAVA" ]; then
    fetch_java || echo "Java를 받지 못했습니다. Java 21 이상을 직접 설치해 주세요 (예: brew install openjdk@21)"
  else
    echo "Java 21 이상이 필요합니다 (예: brew install openjdk@21)"
  fi
fi
command -v git >/dev/null || echo "Git이 필요합니다 (macOS: xcode-select --install, Linux: 배포판의 git 꾸러미)"
docker info >/dev/null 2>&1 || echo "Docker가 꺼져 있거나 없습니다. 없어도 시작은 되지만 격리가 약한 방식으로 실행합니다. 컨테이너로 격리하려면 Docker Desktop 등을 켜세요"
echo "시작: mergeguard start   (브라우저가 http://127.0.0.1:8080 으로 열립니다)"
