# MergeGuard 설치

[English](INSTALL.en.md) | 한국어

소스를 빌드하지 않고, 만들어 둔 실행 묶음을 받아 쓰는 방법이다. 실행 묶음은 [Releases](https://github.com/mergeguard-dev/MergeGuard/releases)에 판마다 올라와 있다.

## 필요한 것

- macOS, Linux 또는 Windows 10 이상 (Windows는 아래 "Windows에서" 참고)
- git. 없어도 켜지지만 저장소를 불러오거나 점검하려면 필요하고, 화면이 설치 방법을 알려 준다.
- Java 21 이상. 없으면 설치 스크립트가 받아 둔다(아래 "Java").
- Docker. 점검할 때 각 버전을 컨테이너에 격리해 실행한다. 없어도 시작은 된다(아래 "Docker가 없을 때").

Node는 필요 없다. 화면은 묶음에 빌드되어 들어 있다.

## 설치

macOS와 Linux에서는 한 줄로 최신 판을 받아 설치한다. Windows는 아래 "Windows에서"를 본다.

```bash
curl -fsSL https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.sh | bash
```

설치 스크립트는 묶음을 `~/.local/share/mergeguard/<판>`에 풀고 `~/.local/bin/mergeguard`를 건다. 관리자 권한을 쓰지 않는다. 받은 묶음은 옆의 `.sha256`과 대조하고, 다르면 설치하지 않는다.

다르게 설치하는 방법:

- **판을 골라 설치.** `install.sh`를 받아 두고 `bash install.sh --version 0.13.1`처럼 판을 적는다. 0.13.0 이하 판은 설치 파일을 내렸으므로(2026-12-24) 고를 수 없다. 그 묶음에는 함께 들어 있는 오픈소스의 라이선스 고지가 일부 빠져 있었다. 릴리스 글과 태그, 소스는 그대로 있다.
- **받아 둔 묶음으로 설치(네트워크 없이).** Releases에서 `mergeguard-<판>.tar.gz`와 `.sha256`, `install.sh`를 받은 뒤:

  ```bash
  bash install.sh --from mergeguard-<판>.tar.gz
  ```

- **최신 판을 찾지 못한다고 나올 때.** 사내 프록시처럼 GitHub의 최신 판 주소가 막힌 곳이다. 위 두 방법 가운데 하나를 쓴다.

설치 폴더 안 `docs/`에 이 문서와 [QUICKSTART](../docs/QUICKSTART.md)(내 프로젝트에 쓰는 순서), AI 연결 안내(`AI-SETUP`), GitHub Action 안내가 함께 들어 있다.

## 시작

```bash
mergeguard start
```

서버가 켜지면 브라우저가 http://127.0.0.1:8080 으로 열린다. GitHub 저장소 주소를 넣어 불러온다. 이어지는 순서는 `docs/QUICKSTART.md`에 있다(거기 적힌 `server/bin/mergeguard`는 설치본에서 `mergeguard`다). 브라우저를 열지 않으려면 `mergeguard start --no-open`으로 켠다(터미널에서 직접 켰을 때만 연다. 스크립트나 다른 프로그램이 켰으면 열지 않는다).

## 예제

처음 켤 때 공지 알림과 실습실 예약 예제 저장소를 작업 폴더의 `data/examples`(기본 `~/.mergeguard/data/examples`)에 풀어 두고 "예제로 써 보기"에 등록한다. 내 저장소를 연결하기 전에 첫 화면의 "예제로 써 보기"에서 두 브랜치를 골라 바로 점검해 볼 수 있다.

- 예제는 묶음 안에 들어 있어 받을 때 네트워크를 쓰지 않는다. git만 있으면 된다.
- 같은 이름(`notice-lab`, `booking-lab`)의 프로젝트나 폴더가 이미 있으면 건드리지 않는다.
- 지우려면 `data/examples`의 그 폴더와 `projects`의 같은 이름 폴더를 함께 지운다. 둘 다 없으면 다음에 켤 때 다시 풀린다.
- 쇼핑과 재고 예제는 설치본에 없다. 소스 폴더의 `lab/` 스크립트로 만든다.

## Java

이 PC에 Java 21 이상이 있으면 그것을 쓴다. 없거나 판이 낮으면 설치 스크립트가 Eclipse Temurin JDK 21(약 200MB)을 설치 폴더 안(`~/.local/share/mergeguard/jdk-21`, Windows는 `%LOCALAPPDATA%\MergeGuard\jdk-21`)에 받아 두고 MergeGuard만 쓴다. 관리자 권한을 쓰지 않고, 이 PC의 다른 Java나 `JAVA_HOME`, PATH는 건드리지 않는다.

- 받을 판과 그 파일의 sha256은 설치 스크립트 안에 고정해 두었다(2026-12-21 기준 `jdk-21.0.13.1+2`, Windows ARM64만 `jdk-21.0.12.1+1`). 파일은 `github.com/adoptium/temurin21-binaries`의 릴리스에서 받고, 받은 파일의 sha256이 고정해 둔 값과 다르면 설치하지 않는다. 고정해 둔 값은 Adoptium API(`api.adoptium.net`)와 GitHub 릴리스의 `.sha256.txt` 두 곳에서 같은 값인지 확인하고 적었다. 판을 올릴 때는 `install.sh`와 `install.ps1`의 표를 함께 고친다.
- 새 JDK는 옆 폴더(`jdk-21.new`)에 다 풀고 실행까지 해 본 다음에 쓰던 폴더와 바꾼다. 받기나 풀기가 도중에 실패해도 쓰던 Java는 남는다.
- `MERGEGUARD_JDK_ARCHIVE`에 파일 경로를 적으면, 그 자리에 이미 받아 둔 파일이 있고 sha256이 맞을 때 다시 받지 않고 그것을 쓴다. 없으면 받은 파일을 그 자리에 남긴다(CI가 매번 받지 않게 하는 용도).
- 받지 않으려면 `install.sh --no-java`(Windows는 `install.ps1 -NoJava`)로 설치하고 Java 21을 직접 설치한다.
- 받아 둔 JDK는 점검하는 저장소를 빌드할 때도 쓰인다. 저장소가 다른 판의 Java를 요구하면 그 판을 직접 설치해 PATH에 두어야 한다.
- 지울 때는 설치 폴더를 지우면 함께 지워진다.

## Docker가 없을 때

Docker가 꺼져 있거나 없어도 MergeGuard는 켜진다. 다만 점검은 각 버전을 컨테이너 대신 이 PC의 프로세스로 띄우는 "약한 격리"로만 할 수 있고, 그렇게 해도 되는지 **처음 한 번 확인을 받는다.**

- 약해지는 것: 점검하는 앱이 바깥 네트워크와 이 PC의 파일에 그대로 닿고, CPU와 메모리 같은 자원 사용에도 제한이 없다. **믿을 수 있는 저장소에만 쓴다.** 남이 올린 코드나 내용을 모르는 저장소는 Docker를 켜고 점검한다.
- 못 쓰는 것: 연결 파일의 `services`(DB 컨테이너 등).
- 터미널에서 `mergeguard start`를 켜면 위 경고와 함께 약한 격리로 점검할지 묻는다. 물음 아래에 답마다 무슨 일이 생기는지 적혀 있다. `yes`(대소문자는 가리지 않음, `y`는 받지 않음)라고 답하면 약한 격리로 켜고 답을 작업 폴더(`~/.mergeguard/data/weak-isolation.json`)에 적어 둔다. 다음부터는 묻지 않고 경고만 다시 보여 준다.
- 그냥 Enter를 누르거나 다른 답을 하면 MergeGuard는 켜지지만 점검은 막혀 있다. 화면 맨 위 알림의 "약한 격리로 점검하기"를 누르면 그때부터 점검할 수 있다. 화면에서 한 확인도 같은 파일에 기억한다. 약한 격리로 켜져 있는 동안에는 화면 맨 위에 "약한 격리로 실행 중"이라는 알림과 같은 경고가 계속 보이고, "확인 취소"로 되돌릴 수 있다.
- 확인하기 전에는 점검 요청을 접수하지 않는다(`WEAK_ISOLATION_NOT_CONFIRMED`). 그래서 점검하는 앱이 한 번도 뜨지 않는다. 확인은 사람이 터미널에 답하거나 화면에서 누른 것만 받는다. 스크립트나 AI 도구가 API로 대신 확인하는 요청은 거절한다. `mergeguard try`(연결 시험)도 같은 확인을 거친다. 약한 격리로 돌았던 실행의 "다시 실행"도 지금 확인이 있을 때만 한다(확인을 취소했거나 Docker로 켠 서버에서는 거절한다).
- 터미널이 아닌 곳(스크립트, CI, 서비스로 등록한 실행)에서는 물을 수 없으므로 약한 격리로 바꾸지 않는다. 전에 한 확인이 남아 있어도 쓰지 않는다. 이런 곳에서 Docker 없이 점검하려면 `mergeguard start --mergeguard.isolation=process`처럼 옵션을 직접 적는다. 이 옵션은 확인을 건너뛰므로, 무엇을 점검하는지 아는 곳에서만 쓴다.
- 컨테이너로 격리하려면 Docker를 켜고 MergeGuard를 다시 시작한다. Docker 설치는 관리자 권한과 재시작이 필요할 수 있어 MergeGuard가 대신 하지 않는다.
- `--mergeguard.isolation=docker`를 직접 적었는데 Docker가 꺼져 있으면 대신 켜지 않고 멈춘다.

- 등록한 프로젝트와 실행 기록은 `~/.mergeguard`에 둔다. `MERGEGUARD_HOME`으로 바꿀 수 있다.
- `mergeguard version`은 설치한 판과 두 폴더를 보여 준다.
- `mergeguard status`는 켜져 있는지와 주소를, `mergeguard stop`은 켜 둔 서버를 끈다(다른 창에서 켠 것도). 켜진 서버는 작업 폴더의 `data/server.json`에 프로세스 번호와 포트를 적어 두고 꺼질 때 지운다. 점검이 도는 동안 끄면 그 점검을 멈추고 띄운 앱, 컨테이너, 임시 폴더를 치운 뒤 꺼진다. PC나 서버가 갑자기 꺼져 남은 것은 다음에 켤 때 치운다. 적어 둔 번호를 다른 프로그램이 쓰고 있으면 끄지 않는다. `mergeguard list`는 등록한 프로젝트를 보여 준다.
- Claude Code 플러그인은 설치 폴더의 `plugin/mergeguard`에 있다. 화면의 "점검 준비"가 붙여 넣을 명령을 보여 준다.

## Windows에서

PowerShell이나 명령 프롬프트(cmd)에서 한다. Git이 필요하다(예: `winget install Git.Git`). Java 21 이상이 없으면 설치 스크립트가 받아 둔다(위 "Java").

Git은 설치 스크립트보다 먼저 깔아도 되고 나중에 깔아도 된다. 터미널에서 직접 돌렸고 Git이 없으면, 설치 스크립트가 winget으로 지금 Git을 설치할지 묻는다. `y`나 `예`를 쳐야 설치하고 Enter만 누르면 설치하지 않는다(약관과 관리자 권한은 winget이 직접 묻는다). 설치하지 않거나 묻지 못하면(스크립트, CI) MergeGuard를 설치한 뒤 Git이 없다고 알린다. `mergeguard start`는 Git이 없어도 켜진다. 화면, 설정, AI 연결은 쓸 수 있고, 화면 위에 "Git이 필요합니다"가 뜨며, 저장소를 불러오거나 점검하면 같은 안내(GIT_MISSING)로 막힌다. Git을 설치한 뒤 MergeGuard를 다시 켜면 된다. `try`, `check`처럼 저장소를 바로 읽는 명령은 Git이 없으면 켜지 않고 이유를 말한다. Git을 방금 설치한 창은 PATH가 예전 것이라 `git` 명령을 모르지만, 설치 스크립트와 `mergeguard`는 새 터미널이 쓰게 될 PATH와 Git의 기본 설치 폴더(`C:\Program Files\Git\cmd` 등)도 직접 찾아보므로 창을 새로 열지 않아도 된다. 기본 위치가 아닌 곳에 설치해 그래도 못 찾으면 새 터미널을 연다.

PowerShell에서 설치 스크립트를 받아 돌리면 최신 판을 설치한다.

```powershell
irm https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.ps1 -OutFile "$env:TEMP\mergeguard-install.ps1"
powershell -ExecutionPolicy Bypass -File "$env:TEMP\mergeguard-install.ps1"
$env:Path += ";$env:LOCALAPPDATA\MergeGuard\bin"
```

받아 둔 묶음으로 설치하려면 Releases에서 `mergeguard-<판>.tar.gz`와 `.sha256`, `install.ps1`을 받은 뒤:

```powershell
powershell -ExecutionPolicy Bypass -File install.ps1 -From mergeguard-<판>.tar.gz
```

- 터미널에서 직접 돌렸으면 다 설치한 뒤 "지금 MergeGuard를 켤까요?"를 묻는다. Enter를 누르면 그 창에서 바로 켜진다(PATH가 아직 옛것이어도 된다). 묻지 않으려면 `-NoStart`를 붙인다.
- 묶음은 `%LOCALAPPDATA%\MergeGuard\<판>`에 풀리고 명령은 `%LOCALAPPDATA%\MergeGuard\bin\mergeguard.cmd`로 생긴다. 이 폴더를 사용자 PATH에 넣으므로 새 터미널부터 `mergeguard`로 쓴다. 설치한 그 창에서 바로 쓰려면 `$env:Path += ";$env:LOCALAPPDATA\MergeGuard\bin"`을 한 번 돌린다(README의 셋째 줄). PATH를 바꾸지 않으려면 `-NoPath`를 붙인다. 관리자 권한을 쓰지 않는다.
- 자료는 `%USERPROFILE%\.mergeguard`에 둔다. 명령은 macOS, Linux와 같다(`mergeguard start`, `register`, `try`, `check` 등).
- 배치 파일(`.bat`, `.cmd`) 안에서 부를 때는 `call mergeguard ...`로 쓴다. `call` 없이 부르면 그 줄에서 배치 파일이 끝난다.
- 지우려면 `%LOCALAPPDATA%\MergeGuard` 폴더를 지운다.
- README의 세 줄은 설치 스크립트를 임시 폴더(`%TEMP%`)에 받아 돌리고, 마지막 줄로 그 창의 PATH에 명령 폴더를 더한다. `powershell -File`로 돌린 설치 스크립트는 따로 뜬 PowerShell이라 사용자 PATH는 바꿔도 부른 창의 PATH는 바꾸지 못하므로, 셋째 줄이 없으면 그 창에서는 `mergeguard`가 "인식되지 않습니다"로 나온다(새 창은 된다). 예전 README처럼 `-OutFile install.ps1`로 받으면 지금 창의 폴더에 파일이 남고, 관리자 창은 `C:\Windows\System32`에서 열린다. 관리자 권한은 필요 없다.
- 릴리스에 올린 `install.ps1`은 그 릴리스의 판에 고정돼 있다(0.11.1부터). 최신 판을 찾으러 GitHub에 묻지 않고, 나중에 새 판이 나와도 그 파일은 자기 판을 설치한다. 새 판을 설치하려면 README의 두 줄을 다시 돌려 새 `install.ps1`을 받는다.
- 0.11.0 이전의 `install.ps1`은 판을 적지 않으면 "최신 판을 찾지 못했습니다"로 멈춘다. 최신 판 주소에서 판을 읽은 뒤 이어지는 검사가 읽은 값을 지워 버리는 잘못이 있었다. 그 파일은 0.13.0 이하의 다른 설치 파일과 함께 내렸다(2026-12-24). 받아 둔 것이 있으면 쓰지 말고 README의 두 줄로 새 `install.ps1`을 받는다.
- 판이 적히지 않은 `install.ps1`(저장소의 것)은 세 가지 방법(넘겨주는 주소, GitHub API, 넘겨 간 주소)으로 차례로 찾고, 모두 실패하면 각각의 이유를 보여 준다.

**Docker.** 각 버전을 컨테이너에 격리해 실행하려면 Docker Desktop(WSL2 방식, 리눅스 컨테이너)이 켜져 있어야 한다. Docker가 없거나 윈도우 컨테이너 방식으로만 켜져 있으면 `mergeguard start`가 약한 격리로 점검해도 되는지 처음 한 번 묻는다(위 "Docker가 없을 때").

**확인한 범위.** GitHub Actions의 Windows 서버(windows-latest)에서 설치, 서버 시작, 프로젝트 등록, 규칙 적용, 예제 점검(프로세스 격리)까지 돌려 위반 1건을 찾는 것을 확인한다(`.github/workflows/windows.yml`). README의 두 줄은 올라 있는 최신 릴리스로, 윈도우 PowerShell 5.1과 System32 폴더에서 밤마다와 릴리스 때 돌려 본다(`.github/workflows/install-latest-windows.yml`). 실제 Windows 10 PC(PowerShell 5.1, 관리자 창)에서 0.11.0의 두 줄이 최신 판 찾기에서 멈춘 것을 사람이 겪었다(2026-12-22). 원인은 스크립트의 잘못(위)이라 어느 PC에서나 같았다. 세 찾는 길은 하나씩 따로 윈도우에서 시험한다(`windows.yml`). 실제 Windows 10 PC(명령 프롬프트, OneDrive 바탕 화면의 한글 경로 폴더)에서 v0.10.0을 `-From`으로 설치하고 Java를 받아 두는 것까지 사람이 확인했다(2026-12-22). 그때 Git을 방금 설치한 같은 창에서는 Git을 찾지 못했고, 그 다음 판부터는 찾는다. Windows에서 Docker 격리로 점검하는 것, Windows PC에서 서버를 켜고 화면을 직접 눌러 보는 것, 단위 테스트 전체를 Windows에서 돌리는 것은 아직 확인하지 못했다. WSL2 안에서는 Linux와 같은 방법으로 설치한다.

## 새 판으로 바꾸기, 지우기

- 새 판: 설치를 다시 하면 새 판 폴더가 생기고 명령이 그쪽을 가리킨다. `~/.mergeguard`의 자료는 그대로다.
- 지우기: `~/.local/share/mergeguard` 폴더와 `~/.local/bin/mergeguard`를 지운다. 자료까지 지우려면 `~/.mergeguard`도 지운다.
- 무료 모델로 연결돼 있으면 MergeGuard를 켤 때 받아 둔 Ollama도 함께 켜진다. 끄려면 연결 화면에서 "AI 없이 쓰기"를 누른다(바로 꺼지고, 다음에 켤 때도 켜지지 않는다). 받거나 켜는 일을 아예 하지 않게 하려면 `mergeguard start --mergeguard.local-runtime=off`로 켜거나 환경 변수 `MERGEGUARD_LOCAL_RUNTIME=off`를 둔다(윈도우 PowerShell은 `$env:MERGEGUARD_LOCAL_RUNTIME="off"`). 따로 설치한 Ollama는 MergeGuard가 켜고 끄지 않는다.
- 연결 화면에서 "무료 모델 설치하고 연결"을 눌렀다면 모델을 돌리는 프로그램(Ollama)이 작업 폴더의 `data/ollama`에 풀려 있다(윈도우에서 잰 크기는 2.3GB). 이 폴더를 지우면 없어진다. 받은 모델(약 1GB)은 Ollama가 쓰는 `~/.ollama/models`(윈도우는 `%USERPROFILE%\.ollama\models`)에 있다. Ollama를 따로 쓰지 않는다면 그 폴더도 지운다.

## 소스 폴더에서 쓰던 사람

소스 폴더의 `server/bin/mergeguard`는 자료를 `server/projects`, `server/data`에 둔다. 설치본은 `~/.mergeguard`를 쓰므로 둘의 프로젝트 목록은 따로다. 옮기려면 두 폴더를 `~/.mergeguard`로 복사한다.

## Homebrew (준비 중)

`packaging/homebrew/mergeguard.rb`에 포뮬러 초안이 있다. 저장소와 Releases는 공개되어 있지만(2026-12-22) tap 저장소를 아직 만들지 않았다. tap에 포뮬러를 올리면 `brew install mergeguard-dev/tap/mergeguard`로 설치할 수 있게 된다. 그때까지는 위의 설치 스크립트를 쓴다.
