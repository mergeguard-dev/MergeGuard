#!/usr/bin/env bash
# 내려받아 바로 쓰는 실행 묶음을 만든다: build/dist/mergeguard-<판>.tar.gz 와 .sha256
#   packaging/build-dist.sh [판]        판을 빼면 VERSION 파일의 값
# 필요한 것: Java 21, Node 20 이상. 켜져 있는 서버의 jar는 건드리지 않는다(따로 빌드한다).
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$PWD"
VERSION="${1:-$(tr -d '[:space:]' < VERSION)}"
case "$VERSION" in *[!0-9A-Za-z.-]*|'') echo "판 이름이 이상합니다: $VERSION" >&2; exit 64 ;; esac
NAME="mergeguard-$VERSION"
OUT="$ROOT/build/dist"
STAGE="$OUT/$NAME"
mkdir -p "$OUT"
rm -rf "${OUT:?}/${NAME:?}" "${OUT:?}/${NAME:?}.tar.gz" "${OUT:?}/${NAME:?}.tar.gz.sha256"
mkdir -p "$STAGE/bin" "$STAGE/lib" "$STAGE/docs"

echo "서버를 빌드합니다..." >&2
(cd server && ./gradlew -q bootJar -PlibsDir=libs-dist)
cp server/build/libs-dist/mergeguard-server.jar "$STAGE/lib/"

echo "실행기를 빌드합니다..." >&2
(cd runner && ./gradlew -q installDist)
cp -R runner/build/install/mergeguard-run "$STAGE/runner"

echo "화면을 빌드합니다..." >&2
(cd web && { [ -d node_modules ] || npm ci --silent; } && npm run build --silent)
cp -R web/dist "$STAGE/web"
# 예시 실행 기록(?mode=fixtures 용)은 만든 PC의 경로가 들어 있어 묶음에서 뺀다.
rm -rf "${STAGE:?}/web/fixtures"

cp packaging/mergeguard "$STAGE/bin/mergeguard"
cp packaging/mergeguard.cmd packaging/mergeguard.ps1 "$STAGE/bin/"   # 윈도우용
chmod +x "$STAGE/bin/mergeguard" "$STAGE/runner/bin/mergeguard-run"
cp -R examples "$STAGE/examples"
cp -R plugin "$STAGE/plugin"
cp docs/QUICKSTART.md packaging/INSTALL.md "$STAGE/docs/"
cp README.md "$STAGE/"
[ ! -f LICENSE ] || cp LICENSE "$STAGE/"
# 함께 들어가는 다른 사람의 라이브러리와 그 라이선스 고지. 실제로 묶음에 들어간 파일에서 읽어 만든다.
# 라이선스 표시를 찾지 못한 것이 있으면 여기서 멈춘다(확인하지 않은 것을 넣지 않는다).
echo "제3자 라이선스 고지를 만듭니다..." >&2
{
  cat packaging/THIRD_PARTY_HEADER.txt
  echo
  java packaging/ThirdPartyNotices.java "$STAGE/lib/mergeguard-server.jar" "$STAGE/runner/lib"
  echo
  node packaging/third-party-web.mjs web
} > "$STAGE/THIRD_PARTY_NOTICES"
echo "$VERSION" > "$STAGE/VERSION"

# 개인 경로나 실행 중 생긴 자료가 섞이지 않았는지 확인한다.
BAD="$(find "$STAGE" \( -name '.env*' -o -name 'project.json' -o -name '*.log' -o -name node_modules -o -name .DS_Store \))"
BAD="$BAD$(grep -rlE '/Users/[A-Za-z0-9._-]+/|/home/[A-Za-z0-9._-]+/' "$STAGE" --exclude='*.jar' || true)"
if [ -n "$BAD" ]; then
  echo "묶음에 넣으면 안 되는 파일이 있습니다:" >&2; echo "$BAD" >&2; exit 1
fi

(cd "$OUT" && COPYFILE_DISABLE=1 tar -czf "$NAME.tar.gz" "$NAME")
(cd "$OUT" && { if command -v sha256sum >/dev/null; then sha256sum "$NAME.tar.gz"; else shasum -a 256 "$NAME.tar.gz"; fi; } > "$NAME.tar.gz.sha256")
rm -rf "${OUT:?}/${NAME:?}"
echo "$OUT/$NAME.tar.gz"
