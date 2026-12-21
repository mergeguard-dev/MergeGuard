# MergeGuard 설치

소스를 빌드하지 않고, 만들어 둔 실행 묶음을 받아 쓰는 방법이다.

## 필요한 것

- macOS 또는 Linux (Windows는 WSL2 안에서)
- Java 21 이상
- Docker (점검할 때 각 버전을 격리해 실행한다)
- git

Node는 필요 없다. 화면은 묶음에 빌드되어 들어 있다.

## 설치

Releases에서 `mergeguard-<판>.tar.gz`와 `.sha256`, `install.sh`를 받은 뒤:

```bash
bash install.sh --from mergeguard-<판>.tar.gz
```

저장소를 볼 수 있는 GitHub 로그인(`gh auth login`)이 되어 있으면 받는 것까지 한 번에 한다:

```bash
bash install.sh
```

설치 스크립트는 묶음을 `~/.local/share/mergeguard/<판>`에 풀고 `~/.local/bin/mergeguard`를 건다. 관리자 권한을 쓰지 않는다.

## 시작

```bash
mergeguard start
```

브라우저에서 http://127.0.0.1:8080 을 열고 GitHub 저장소 주소를 넣어 불러온다. 이어지는 순서는 `docs/QUICKSTART.md`에 있다.

- 등록한 프로젝트와 실행 기록은 `~/.mergeguard`에 둔다. `MERGEGUARD_HOME`으로 바꿀 수 있다.
- `mergeguard version`은 설치한 판과 두 폴더를 보여 준다.
- Claude Code 플러그인은 설치 폴더의 `plugin/mergeguard`에 있다. 화면의 "점검 준비"가 붙여 넣을 명령을 보여 준다.

## 새 판으로 바꾸기, 지우기

- 새 판: 설치를 다시 하면 새 판 폴더가 생기고 명령이 그쪽을 가리킨다. `~/.mergeguard`의 자료는 그대로다.
- 지우기: `~/.local/share/mergeguard` 폴더와 `~/.local/bin/mergeguard`를 지운다. 자료까지 지우려면 `~/.mergeguard`도 지운다.

## 소스 폴더에서 쓰던 사람

소스 폴더의 `server/bin/mergeguard`는 자료를 `server/projects`, `server/data`에 둔다. 설치본은 `~/.mergeguard`를 쓰므로 둘의 프로젝트 목록은 따로다. 옮기려면 두 폴더를 `~/.mergeguard`로 복사한다.

## Homebrew (준비 중)

`packaging/homebrew/mergeguard.rb`에 포뮬러 초안이 있다. 저장소를 공개하고 Release를 만든 뒤 tap 저장소에 올리면 `brew install mergeguard-dev/tap/mergeguard`로 설치할 수 있다. 아직 올리지 않았으므로 지금은 위의 설치 스크립트를 쓴다.
