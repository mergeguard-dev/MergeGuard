# MergeGuard 설치

소스를 빌드하지 않고, 만들어 둔 실행 묶음을 받아 쓰는 방법이다.

## 필요한 것

- macOS, Linux 또는 Windows 10 이상 (Windows는 아래 "Windows에서" 참고)
- git
- Java 21 이상. 없으면 설치 스크립트가 받아 둔다(아래 "Java").
- Docker. 점검할 때 각 버전을 컨테이너에 격리해 실행한다. 없어도 시작은 된다(아래 "Docker가 없을 때").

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

서버가 켜지면 브라우저가 http://127.0.0.1:8080 으로 열린다. GitHub 저장소 주소를 넣어 불러온다. 이어지는 순서는 `docs/QUICKSTART.md`에 있다. 브라우저를 열지 않으려면 `mergeguard start --no-open`으로 켠다(터미널에서 직접 켰을 때만 연다. 스크립트나 다른 프로그램이 켰으면 열지 않는다).

## Java

이 PC에 Java 21 이상이 있으면 그것을 쓴다. 없거나 판이 낮으면 설치 스크립트가 Eclipse Temurin JDK 21(약 200MB)을 설치 폴더 안(`~/.local/share/mergeguard/jdk-21`, Windows는 `%LOCALAPPDATA%\MergeGuard\jdk-21`)에 받아 두고 MergeGuard만 쓴다. 관리자 권한을 쓰지 않고, 이 PC의 다른 Java나 `JAVA_HOME`, PATH는 건드리지 않는다.

- 받는 곳은 Adoptium의 공개 주소(`api.adoptium.net`이 알려 주는 `github.com/adoptium`의 파일)이고, 함께 받은 sha256과 대조해 다르면 쓰지 않는다.
- 받지 않으려면 `install.sh --no-java`(Windows는 `install.ps1 -NoJava`)로 설치하고 Java 21을 직접 설치한다.
- 받아 둔 JDK는 점검하는 저장소를 빌드할 때도 쓰인다. 저장소가 다른 판의 Java를 요구하면 그 판을 직접 설치해 PATH에 두어야 한다.
- 지울 때는 설치 폴더를 지우면 함께 지워진다.

## Docker가 없을 때

Docker가 꺼져 있거나 없으면 `mergeguard start`는 멈추지 않고 각 버전을 이 PC의 프로세스로 띄우는 방식(`--mergeguard.isolation=process`)으로 켠다. 터미널과 화면 맨 위에 "약한 격리로 실행 중"이라고 알린다.

- 약해지는 것: 점검하는 앱이 바깥 네트워크와 이 PC의 파일에 닿을 수 있다. 믿을 수 있는 저장소에만 쓴다.
- 못 쓰는 것: 연결 파일의 `services`(DB 컨테이너 등).
- 컨테이너로 격리하려면 Docker를 켜고 MergeGuard를 다시 시작한다. Docker 설치는 관리자 권한과 재시작이 필요할 수 있어 MergeGuard가 대신 하지 않는다.
- `--mergeguard.isolation=docker`를 직접 적었는데 Docker가 꺼져 있으면 대신 켜지 않고 멈춘다.

- 등록한 프로젝트와 실행 기록은 `~/.mergeguard`에 둔다. `MERGEGUARD_HOME`으로 바꿀 수 있다.
- `mergeguard version`은 설치한 판과 두 폴더를 보여 준다.
- Claude Code 플러그인은 설치 폴더의 `plugin/mergeguard`에 있다. 화면의 "점검 준비"가 붙여 넣을 명령을 보여 준다.

## Windows에서

PowerShell에서 한다. Git이 필요하다(예: `winget install Git.Git`). Java 21 이상이 없으면 설치 스크립트가 받아 둔다(위 "Java").

Releases에서 `mergeguard-<판>.tar.gz`와 `.sha256`, `install.ps1`을 받은 뒤:

```powershell
powershell -ExecutionPolicy Bypass -File install.ps1 -From mergeguard-<판>.tar.gz
```

- 묶음은 `%LOCALAPPDATA%\MergeGuard\<판>`에 풀리고 명령은 `%LOCALAPPDATA%\MergeGuard\bin\mergeguard.cmd`로 생긴다. 이 폴더를 사용자 PATH에 넣으므로 새 터미널부터 `mergeguard`로 쓴다. PATH를 바꾸지 않으려면 `-NoPath`를 붙인다. 관리자 권한을 쓰지 않는다.
- 자료는 `%USERPROFILE%\.mergeguard`에 둔다. 명령은 macOS, Linux와 같다(`mergeguard start`, `register`, `try`, `check` 등).
- 배치 파일(`.bat`, `.cmd`) 안에서 부를 때는 `call mergeguard ...`로 쓴다. `call` 없이 부르면 그 줄에서 배치 파일이 끝난다.
- 지우려면 `%LOCALAPPDATA%\MergeGuard` 폴더를 지운다.

**Docker.** 각 버전을 컨테이너에 격리해 실행하려면 Docker Desktop(WSL2 방식, 리눅스 컨테이너)이 켜져 있어야 한다. Docker가 없거나 윈도우 컨테이너 방식으로만 켜져 있으면 `mergeguard start`가 약한 격리로 켠다(위 "Docker가 없을 때").

**확인한 범위.** GitHub Actions의 Windows 서버(windows-latest)에서 설치, 서버 시작, 프로젝트 등록, 규칙 적용, 예제 점검(프로세스 격리)까지 돌려 위반 1건을 찾는 것을 확인한다(`.github/workflows/windows.yml`). Windows에서 Docker 격리로 점검하는 것, Windows 11 데스크톱에서 화면을 직접 눌러 보는 것, 단위 테스트 전체를 Windows에서 돌리는 것은 아직 확인하지 못했다. WSL2 안에서는 Linux와 같은 방법으로 설치한다.

## 새 판으로 바꾸기, 지우기

- 새 판: 설치를 다시 하면 새 판 폴더가 생기고 명령이 그쪽을 가리킨다. `~/.mergeguard`의 자료는 그대로다.
- 지우기: `~/.local/share/mergeguard` 폴더와 `~/.local/bin/mergeguard`를 지운다. 자료까지 지우려면 `~/.mergeguard`도 지운다.

## 소스 폴더에서 쓰던 사람

소스 폴더의 `server/bin/mergeguard`는 자료를 `server/projects`, `server/data`에 둔다. 설치본은 `~/.mergeguard`를 쓰므로 둘의 프로젝트 목록은 따로다. 옮기려면 두 폴더를 `~/.mergeguard`로 복사한다.

## Homebrew (준비 중)

`packaging/homebrew/mergeguard.rb`에 포뮬러 초안이 있다. 저장소를 공개하고 Release를 만든 뒤 tap 저장소에 올리면 `brew install mergeguard-dev/tap/mergeguard`로 설치할 수 있다. 아직 올리지 않았으므로 지금은 위의 설치 스크립트를 쓴다.
