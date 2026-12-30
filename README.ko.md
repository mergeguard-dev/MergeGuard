<div align="center">

[English](README.md) · **한국어**

# MergeGuard

**합치기 전에, 합친 뒤를 먼저 확인하세요**

Git이 충돌 없이 합쳐 주고 테스트도 모두 통과했는데, 합친 뒤에야 드러나는 오류가 있습니다.<br>
MergeGuard는 **갈라지기 전, 각 브랜치, 합친 뒤**의 코드를 같은 입력으로 실제로 빌드해 돌려 보고,<br>
합친 결과에서만 처음 깨지는 규칙을 근거와 함께 보여 줍니다.

계명대학교 AI+X WINTER CHALLENGE 2027 · 장복이들

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

</div>

> 이 README는 영어판과 한국어판이 있고, 두 판의 절과 내용이 같습니다. 맨 위의 링크로 바꿔 볼 수 있습니다.

![번들 예제(실습실 예약)를 점검하는 화면. 네 버전을 돌리고, 합친 결과에서만 같은 실습실 예약이 겹친다](docs/images/demo.gif)

## 어떤 문제를 푸나

한 팀에서 두 사람이 공지 알림 기능을 각자 고친다고 해 봅시다.

- **브랜치 A**는 학과를 구독한 학생에게 알림을 보냅니다.
- **브랜치 B**는 키워드를 구독한 학생에게 알림을 보냅니다.

두 브랜치는 서로 다른 파일을 고쳤기 때문에 Git은 충돌 없이 합칩니다. 각자의 테스트도 통과하고, 합친 뒤의 테스트도 통과합니다. 그런데 학과와 키워드를 둘 다 구독한 학생 8명은 같은 공지를 두 번 받습니다.

이런 오류는 코드 줄이 겹쳐서 생기는 충돌이 아니라 **기능이 겹쳐서 생기는 충돌**입니다. Git은 줄만 보고, 테스트는 각자 자기 기능만 확인하기 때문에 둘 다 놓칩니다. MergeGuard는 이 틈을 병합 전에 메웁니다.

## 어떻게 찾나

핵심은 **같은 입력을 네 버전에 똑같이 넣고 비교하는 것**입니다.

```mermaid
flowchart LR
    BASE["갈라지기 전<br>BASE"] --> A["브랜치 A"]
    BASE --> B["브랜치 B"]
    A --> M["합친 결과<br>MERGED"]
    B --> M
    M -.->|고친 뒤 다시 확인| F["수정본<br>FIXED"]

    classDef ok fill:#1f3a2d,stroke:#3fb950,color:#e6edf3
    classDef bad fill:#4a1f1f,stroke:#f85149,color:#e6edf3
    classDef fix fill:#1f2f4a,stroke:#58a6ff,color:#e6edf3
    class BASE,A,B ok
    class M bad
    class F fix
```

1. 두 브랜치를 고르면 갈라지기 전, 브랜치 A, 브랜치 B, 합친 결과 네 버전을 각각 빌드합니다.
2. 버전마다 새 컨테이너에서 앱을 켜고 같은 요청을 순서대로 보냅니다.
3. 앱이 원래 가진 API로 결과를 읽어 옵니다.
4. 사람이 미리 승인한 규칙으로 네 버전을 판정합니다.
5. A와 B에서는 지켜지다가 합친 결과에서만 깨진 규칙이 있으면 "지금 합치면 안 됩니다"라고 알리고, 누구에게 무엇이 잘못됐는지 보여 줍니다.
6. 고친 브랜치를 넣으면 같은 입력으로 다시 돌려 문제가 사라졌는지 확인합니다.

이미 한쪽 브랜치에서부터 깨져 있던 규칙은 병합 때문에 생긴 문제가 아니므로 따로 구분합니다. 빌드가 실패했거나 결과를 읽지 못한 경우는 통과로 치지 않습니다.

MergeGuard는 점검하는 저장소를 바꾸지 않습니다.

## 빠르게 시작하기

> **상태.** 공개 미리보기입니다. 첫 정식 판은 2027년 1월에 낼 예정입니다. 아래 명령은 [Releases](https://github.com/mergeguard-dev/MergeGuard/releases) 페이지의 최신 판을 설치합니다.

Git 2.38 이상이 필요합니다. 버전마다 따로 컨테이너에서 돌리도록 Docker를 권합니다. Java 21이 없으면 설치 폴더에 받아 둡니다(판과 sha256을 고정해 둔 Eclipse Temurin).

**macOS와 Linux**

```bash
curl -fsSL https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.sh | bash
```

```bash
mergeguard start
```

**Windows (PowerShell)**

```powershell
irm https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.ps1 -OutFile "$env:TEMP\mergeguard-install.ps1"
powershell -ExecutionPolicy Bypass -File "$env:TEMP\mergeguard-install.ps1"
$env:Path += ";$env:LOCALAPPDATA\MergeGuard\bin"
```

세 번째 줄은 설치한 그 창에서 바로 `mergeguard start`를 쓸 수 있게 합니다. 새로 여는 창은 따로 하지 않아도 됩니다. 설치 스크립트는 임시 폴더에 받으므로 관리자 창(`C:\Windows\System32`에서 열림)에서 돌려도 그 폴더에 파일이 남지 않습니다.

Windows에서는 Git을 방금 설치한 창에서도 터미널을 새로 열지 않고 이어서 쓸 수 있습니다. 받아 둔 묶음으로 설치하는 방법 같은 다른 설치 방법과, Windows에서 확인한 범위와 확인하지 못한 범위는 [packaging/INSTALL.md](packaging/INSTALL.md)에 있습니다.

**Homebrew**는 준비 중입니다(`brew install mergeguard-dev/tap/mergeguard`). 포뮬러 초안은 [packaging/homebrew](packaging/homebrew)에 있고, tap 저장소는 아직 없습니다.

`mergeguard start`는 브라우저로 `http://127.0.0.1:8080`을 엽니다. 첫 화면의 **예제로 써 보기**를 누르면 설치 직후 들어 있는 예제 저장소 둘 가운데 하나로 바로 점검해 볼 수 있습니다. 따로 준비할 것은 없습니다.

내 Spring Boot 프로젝트를 점검하려면 첫 화면에 GitHub 주소를 넣고 세 단계(연결 파일, 규칙, 점검)를 따라갑니다. 순서, 플러그인 설치, 로그인이나 DB가 필요한 앱의 설정은 [docs/QUICKSTART.md](docs/QUICKSTART.md)에 있습니다.

**Docker가 꺼져 있으면** 점검하는 앱을 컨테이너 대신 이 PC의 프로세스로 띄우는 "약한 격리"로 점검할 수 있습니다. 약한 격리에서는 점검하는 앱이 네트워크와 이 PC의 파일에 그대로 닿고 자원 사용에도 제한이 없습니다. 그래서 **믿을 수 있는 저장소에만 쓰세요.** 남이 올린 코드나 내용을 모르는 저장소는 Docker를 켜고 점검해야 합니다. MergeGuard는 약한 격리로 점검해도 되는지 처음 한 번 묻습니다. 터미널에서 `mergeguard start`를 켤 때 묻고, 거기서 답하지 않았으면 화면 맨 위의 알림에서 확인할 수 있습니다. 확인하기 전에는 점검이 접수되지 않아 점검하는 앱이 뜨지 않습니다. 답은 이 PC(`~/.mergeguard/data/weak-isolation.json`)에 기억하고, 화면의 "확인 취소"로 되돌립니다. 스크립트나 CI처럼 터미널이 아닌 곳에서 켜면 묻지 않고 약한 격리로 바꾸지도 않습니다. 그런 곳에서는 `mergeguard start --mergeguard.isolation=process`처럼 옵션을 직접 적었을 때만 약한 격리로 켭니다.

## 화면으로 보기

### 내 저장소에서 시작

첫 화면에 GitHub 저장소 주소를 넣으면 이 PC로 받아 와 등록합니다. 받아 온 저장소를 바꾸거나 어디로 올리지 않습니다. 주소는 브라우저나 git에서 복사한 그대로 붙여 넣으면 됩니다. `github.com/소유자/저장소`, `git@github.com:소유자/저장소.git`, `/tree/main`이나 `/pull/12`로 끝나는 주소도 받습니다. 아직 점검할 수 없는 저장소(최상위에 Gradle Wrapper나 Maven 빌드가 없거나 Spring Boot 프로젝트가 아님)면 불러온 직후 화면이 이유를 알려 주고, 이 PC에 받아 둔 것을 그 자리에서 지울 수 있습니다.

![첫 화면. GitHub 저장소 주소를 넣어 불러온다](docs/images/home.png)

처음 켜면 한 번, 단계별 안내(`#/start`)가 먼저 뜹니다. GitHub 로그인(비공개 저장소에만), AI 연결(없어도 됨), 저장소 불러오기, 연결 파일과 규칙 승인, 첫 점검 순서로, 지금 어디까지 했는지와 다음에 누를 곳을 보여 줍니다. 위 메뉴의 "도움말"에서 다시 볼 수 있습니다. 도움말 화면(`#/help`)은 개념 설명(연결 파일이 무엇인지, 규칙 종류 다섯 가지, 어떤 저장소가 되는지, 결과 읽는 법)과 자주 묻는 것이 먼저 나오고, 오류별 안내는 그 아래에 접혀 있습니다. "영상으로 보는 사용법"(`#/howto`)에서는 하려는 일을 고르면 그 부분만 5~41초짜리 영상으로 보여 줍니다. 영상 23개는 설치본에 들어 있어 인터넷 없이 나오고, 설치하지 않고 보려면 [데모 사이트의 사용법 영상](https://mergeguard-dev.github.io/MergeGuard/#/howto)을 엽니다. 같은 목록은 [docs/HOWTO.md](docs/HOWTO.md)에 있습니다.

화면 위쪽에 언어를 고르는 단추(한 / EN)가 있습니다. 처음에는 브라우저 언어를 따르고, 고른 언어를 기억합니다. 영어로는 지금 메뉴, 처음 쓰는 방법, 도움말, 영상 사용법의 글까지 볼 수 있고, 나머지 화면과 오류 안내는 아직 한국어입니다.

오류가 나면 그 자리에 원인 한 줄과 "해결 방법 보기"가 붙고, 누르면 그 오류의 안내 화면(`#/help/errors/<코드>`)으로 갑니다. 안내 화면은 왜 생겼는지, 할 일(맥, 윈도우, 리눅스에 맞춰), 바로 가기 버튼을 보여 줍니다. 터미널 명령도 오류 아래에 같은 안내를 적습니다. 안내는 고정된 글이라 AI 없이, 서버가 꺼져 있어도 보입니다. 연결한 AI가 없거나 답하지 못하면 멈추지 않고 AI 없이 만드는 길로 이어 갑니다.

### 점검 준비 3단계

불러온 저장소는 연결 파일, 규칙, 점검 순서로 준비합니다. 연결 파일에는 네 버전에 똑같이 보낼 요청과 결과를 읽을 주소를 적습니다. 규칙은 Claude가 초안을 쓰거나 사람이 직접 쓰고, **사람이 승인한 규칙만** 판정에 씁니다. 승인하거나 거절한 뒤에도 규칙 목록에서 결정을 취소하거나("승인 취소"), 고쳐서 다시 넣거나("고치기"), 지울 수 있습니다("지우기"). 고친 규칙은 초안으로 돌아가므로 다시 승인해야 판정에 쓰입니다.

AI를 연결해 두었으면 이 화면의 "AI에게 준비 맡기기" 하나로 연결 파일 초안과 규칙 후보를 받습니다. 서버가 소스를 읽어 연결한 AI에게 맡기고, 두 브랜치를 실제로 띄워 시험한 뒤, 실패하면 AI에게 고치게 합니다. 한 번 누르면 AI를 최대 4번 부르므로 유료 서비스면 그만큼 요금이 나갈 수 있고, 사람이 읽기 전의 AI 초안으로 그 저장소의 앱을 이 PC에서 실제로 띄웁니다. 두 가지는 버튼 바로 위에도 적혀 있습니다. 믿을 수 있는 저장소에서만 누르세요. 플러그인을 설치하거나 터미널을 열 필요가 없습니다. 사용자가 하는 일은 초안과 후보를 읽고 승인하는 것입니다. Claude Code에 맡기는 길과 직접 쓰는 길도 그대로 있습니다.

![프로젝트 화면. 연결 파일, 규칙, 점검 순서로 준비 상태를 보여 준다](docs/images/prepare.png)

### 점검 결과

결과 화면은 어느 버전에서 처음 깨졌는지, 누구에게 무엇이 잘못됐는지, 고친 뒤 사라졌는지를 차례로 보여 줍니다. 아래는 실습실 예약 예제입니다. 한 브랜치는 기존 예약을 10분 연장하고 다른 브랜치는 새 예약을 받는데, 합치면 같은 실습실 예약이 10분 겹칩니다.

![실습실 예약 예제의 점검 결과 화면. 합치면 같은 실습실 예약이 10분 겹친다](docs/images/result-booking.png)

점검이 오래 걸리거나 브랜치를 잘못 골랐으면 결과 화면의 "점검 취소"로 멈출 수 있습니다. 돌던 빌드와 앱을 끝내고, 그 점검이 띄운 컨테이너와 임시 폴더를 치웁니다. 터미널의 `mergeguard check`는 Ctrl+C로 멈추면 똑같이 취소합니다. 취소한 점검은 판정 없이 "취소함"으로 남고, 통과로 세지 않습니다.

화면의 숫자는 모두 실행 기록과 입력 파일에서 읽거나 계산한 값입니다. 코드에 시연용 숫자를 적어 두지 않았습니다.

### 입력 여러 개를 한 번에 점검

점검 화면의 "입력 여러 개로 한 번에 점검"에 입력을 담으면 담은 입력을 차례로 모두 돌리고, 입력별 결과와 전체 결과를 한 화면에 보여 줍니다. 하나라도 규칙 위반이면 전체가 규칙 위반이고, 판정하지 못한 입력이 하나라도 있으면 전체는 "문제 없음"이 아니라 판정 보류입니다. 입력마다의 판정은 입력 하나로 점검할 때와 같은 방법으로 냅니다. 모든 입력은 접수한 순간의 같은 커밋에서 돌고, 같은 커밋의 빌드는 한 번만 한 뒤 다시 씁니다. 앱은 입력마다 새로 띄웁니다.

위반을 찾은 입력이나 꼭 확인할 입력은 결과 화면의 "이 입력을 늘 돌릴 상황으로 저장"으로 프로젝트에 저장해 둡니다. 다음 점검에서 저장한 상황을 한 번에 담아 모두 돌릴 수 있습니다.

```bash
mergeguard check my-shop feature/coupon feature/point --inputs cases/     # 폴더의 .json 전부
mergeguard check my-shop feature/coupon feature/point --input a.json --input b.json
mergeguard check my-shop feature/coupon feature/point --saved             # 저장한 상황 전부
```

종료 코드는 전체 결과를 따릅니다(모두 문제 없음 0, 하나라도 위반 1, Git 충돌 2, 판정하지 못한 입력이 있으면 3). `mergeguard export`는 저장한 상황을 `mergeguard/inputs/`에 함께 쓰고, GitHub Action은 그 폴더의 입력을 모두 돌립니다.

## 들어 있는 예제

설치본은 처음 켤 때 공지 알림과 실습실 예약 예제 저장소를 작업 폴더(`~/.mergeguard/data/examples`)에 풀어 둡니다. 첫 화면의 "예제로 써 보기"를 누르면 설치 직후 바로 돌려 볼 수 있습니다.

| 예제 | 두 브랜치 | 합친 뒤에만 생기는 문제 |
|---|---|---|
| 공지 알림 | 학과 구독, 키워드 구독 | 둘 다 구독한 학생이 같은 알림을 두 번 받는다 |
| 실습실 예약 | 예약 연장, 새 예약 | 같은 실습실 예약 시간이 겹친다 |
| 쇼핑, 재고 | 실험용 저장소 | 내 프로젝트를 연결하는 방법을 보여 주는 예시 |

![공지 알림 예제의 점검 결과 화면. 합치면 학생 8명이 같은 알림을 2번 받는다](docs/images/result-notice.png)

설치본에는 공지 알림과 실습실 예약 예제가 들어 있습니다. 쇼핑과 재고 예제는 [lab/](lab)의 스크립트로 제품 폴더 밖에 따로 만들어 등록합니다([docs/QUICKSTART.md](docs/QUICKSTART.md)의 "예시로 먼저 해 보기").

## AI는 어디까지 하나

AI는 **제안**만 합니다. 판정은 하지 않습니다.

- 시험 입력, 연결 파일 초안, 규칙 초안은 AI가 쓸 수 있습니다.
- 판정은 AI와 독립된 검증기가 승인된 규칙대로 합니다.
- 규칙을 승인하거나 제안을 채택하는 일은 사람이 화면이나 터미널에서 직접 합니다.

AI를 하나도 연결하지 않아도 MergeGuard를 쓸 수 있습니다. 쓰는 길은 다음과 같고, **키 만들기부터 연결 끊기까지 하나하나는 [docs/AI-SETUP.ko.md](docs/AI-SETUP.ko.md)에 단계별로 있습니다**.

| 길 | 설명 |
|---|---|
| AI 없이 | 연결 파일은 프로젝트 화면의 "화면에서 직접 쓰기" 양식에서 씁니다. 모든 브랜치에서 찾은 API 주소를 골라 넣으면 본문 칸, 입력 형식, 예시 입력이 함께 채워지고, 로그인 요청과 머리글, 함께 띄울 DB와 환경 변수도 양식에서 채우고(저장소의 빌드 파일과 설정 파일에서 읽은 것을 먼저 권합니다), 양식에 없는 몇 항목만 JSON으로 적습니다. "이 브랜치로 연결 시험"으로 확인하면 읽은 표가 그대로 나옵니다. 규칙은 "양식으로 규칙 쓰기"에서 넣고, 필드 이름은 연결 시험에서 본 것 가운데 고릅니다. "시험 상황 자동으로 만들기"는 두 브랜치의 변경과 입력 형식만 읽습니다. 코드의 뜻은 읽지 못해 원인 설명과 수정안은 나오지 않습니다. 위반 내용과 버전별 실행 기록은 그대로 볼 수 있습니다 |
| Claude Code | 아래의 플러그인 명령. 별도의 유료 API 호출 없이 Claude Code 안에서 동작합니다 |
| 다른 MCP 도구 | Cursor, VS Code(Copilot), Gemini CLI, Codex. [docs/MCP-CLIENTS.md](docs/MCP-CLIENTS.md) |
| 연결한 AI | **연결** 화면에서 무료 모델을 설치하거나 가진 AI를 연결합니다. 그러면 점검 화면의 "연결한 AI에게 맡기기"가 시험 상황을 제안합니다. 규칙 위반이 나온 결과 화면의 "AI에게 원인 묻기"는 두 변경이 어디서 만나 깨졌는지 설명하고, 서버가 AI가 든 근거(코드 인용, 실행 기록의 행 수)를 저장소와 실행 기록에서 직접 확인해 맞는지 표시합니다. 규칙 양식의 "이 문장으로 AI에게 초안 맡기기"는 적은 문장을 규칙 초안으로 옮깁니다. 초안은 사람이 읽고 승인하기 전에는 판정에 쓰이지 않고, 판정은 AI의 설명과 상관없이 실행 결과로 합니다. 원인 설명을 받은 뒤 "AI에게 수정안 받기"를 누르면 합친 코드에 대한 수정안(변경 내용)이 제안으로 붙습니다. 변경을 읽고 채택해야 새 브랜치가 생기고, 그 브랜치를 같은 입력으로 다시 점검한 결과로 위반이 사라졌는지 봅니다 |

"연결" 화면에는 위에서부터 다음 순서로 나옵니다.

1. **무료 모델 쓰기** (버튼 하나, "무료 모델 설치하고 연결")
2. **Claude Code로 쓰기**. 이 PC에 Claude Code가 있는지 보고 쓰는 순서나 설치 순서를 보여 줍니다
3. **OpenRouter 계정으로 로그인**

Anthropic·OpenAI·Gemini의 키나 OpenAI와 같은 형식을 받는 다른 주소로 연결하는 곳은 **고급: API 키로 직접 연결**에 접혀 있습니다. 0.11.1부터는 키를 저장하자마자 짧은 글 하나를 보내 답이 오는지 확인하고, 답이 오지 않으면 "연결됨" 대신 이유를 보여 줍니다(0.11.0에서는 "연결 시험"을 따로 누릅니다). MergeGuard는 Claude 로그인을 받거나 대신 쓰지 않습니다. Claude Code는 사용자가 자기 Claude Code 안에서 플러그인 명령으로 씁니다.

외부 AI 연결은 사용자가 직접 켜는 선택 기능입니다. 연결하지 않으면 유료 호출이 없고, 연결한 뒤에도 사용자가 버튼을 눌렀을 때만 그 서비스를 부릅니다. 키와 토큰은 이 PC의 파일에만 두고 응답, 기록, 로그에 남기지 않습니다. 무엇이 언제 이 PC 밖으로 나가는지는 [docs/PRIVACY.md](docs/PRIVACY.md)에 있습니다.

비공개 저장소를 주소로 불러오려면 "연결"에서 GitHub 로그인을 합니다. GitHub의 OAuth 앱에는 읽기 전용 권한이 따로 없어서 `repo` 권한을 요청하지만, 토큰은 이 PC에만 저장하고 저장소를 받아 오고 새로 고치는 데에만 씁니다. 공개 저장소이거나 이 PC의 git이 이미 로그인돼 있으면 필요 없습니다.

### Claude Code 플러그인

| 명령 | 하는 일 |
|---|---|
| `/mergeguard:setup` | 저장소의 API와 두 브랜치를 읽어 연결 파일 초안을 쓰고 한 번 띄워 시험한다 |
| `/mergeguard:rules` | 요구사항을 규칙 초안으로 옮긴다 |
| `/mergeguard:check` | 두 브랜치를 합치기 전에 점검한다 |

MergeGuard를 먼저 켜고(`mergeguard start`) Claude Code에서 두 줄을 입력합니다.

```text
/plugin marketplace add mergeguard-dev/MergeGuard
/plugin install mergeguard@mergeguard
```

`/mcp`에 `mergeguard`가 connected로 보이면 됩니다. 서버가 다른 주소에서 돌면 Claude Code를 켜기 전에 `MERGEGUARD_URL`을 둡니다. 자세한 것은 [plugin/mergeguard/README.md](plugin/mergeguard/README.md)에 있습니다.

### 무료 로컬 모델

"무료 모델 설치하고 연결"을 누르면 `qwen2.5-coder:1.5b`(약 1GB)를 받아 연결합니다. 계정과 키가 필요 없고 코드가 이 PC 밖으로 나가지 않습니다. 다만 작은 모델이라 제안이 서툽니다. 형식에 맞지 않는 제안이 섞이고, 예제에서 충돌을 드러내는 입력은 만들지 못했습니다. 그래서 무료 모델일 때 연결 파일 초안은 서버가 소스를 읽어 만들고, 규칙 후보는 두 브랜치의 시험에서 지켜진 조건으로 냅니다. 연결 화면의 "받을 모델"에서 더 큰 `qwen2.5-coder:7b`(약 4.7GB, 더 느림)를 고를 수도 있습니다.

모델은 [Ollama](https://ollama.com)에서 돕니다. Ollama가 켜져 있지 않으면 설치본이 같은 누름으로 Ollama까지 받습니다.

- **Windows**는 1.8GB를 받아 2.3GB로 풉니다. 받는 동안 7GB쯤 비어 있어야 합니다.
- **macOS**는 0.2GB를 받습니다.
- **Linux**는 1.8GB를 받는데, `zstd`가 있을 때만 받습니다. `zstd`가 없으면 `sudo apt install zstd`(Fedora는 `sudo dnf install zstd`)로 설치하거나 Ollama를 직접 설치해 켜 둡니다. 0.11.1부터는 연결 화면이 이 명령을 보여 주고, 설치한 뒤 "다시 확인"을 누르면 단추가 생깁니다.
- 소스 폴더에서 켠 서버는 Ollama를 받지 않습니다. 직접 설치해 켜 둡니다.

판과 sha256을 정해 둔 파일만 받고, 정해 둔 크기보다 많이 오면 멈추고 지웁니다. 받다가 연결이 끊기면 받은 데부터 이어 받습니다. 받는 중에 디스크가 차면 연결 화면에 남은 공간, 필요한 공간, 비울 곳을 보여 주고, 비운 뒤 다시 누르면 이어서 받습니다. 시스템에 설치하지 않고 작업 폴더의 `data/ollama`에 풀어 둡니다. 지우려면 그 폴더를 지웁니다.

MergeGuard는 자기가 받은 Ollama를 켜고 끕니다.

- 무료 모델로 연결돼 있으면 MergeGuard를 켤 때 Ollama도 함께 켜집니다.
- 연결 화면에서 "AI 없이 쓰기"를 누르거나 다른 AI로 바꾸면 바로 꺼집니다.
- 따로 설치해 켜 둔 Ollama는 MergeGuard가 끄지 않습니다.
- Ollama를 받고 켜는 일을 아예 하지 않게 하려면 `mergeguard start --mergeguard.local-runtime=off`로 켜거나 환경 변수 `MERGEGUARD_LOCAL_RUNTIME=off`를 둡니다.

다른 AI가 이미 연결돼 있으면 바꾸기 전에 묻습니다.

### 환경 변수로 AI 연결하기

서버나 CI처럼 연결 화면을 누를 사람이 없을 때는 `mergeguard start` 전에 `MERGEGUARD_AI_API_KEY`를 둡니다(필요하면 `MERGEGUARD_AI_PROVIDER`, `MERGEGUARD_AI_MODEL`도). 서비스는 키 모양으로 고릅니다. Anthropic 키(`sk-ant-…`)면 Claude, OpenAI 키(`sk-proj-…`, `sk-svcacct-…`, `sk-admin-…`)면 GPT(기본 `gpt-5-nano`), `sk-or-…`면 OpenRouter, `AIza…`면 Gemini입니다. 그 밖의 모양은, 여러 회사가 쓰는 그냥 `sk-…`도, 짐작하지 않습니다. 키가 엉뚱한 회사로 가지 않게 `MERGEGUARD_AI_PROVIDER`를 적기 전에는 켜지 않습니다. 짐작과 다르게 쓸 때도 `MERGEGUARD_AI_PROVIDER`를 적습니다. `MERGEGUARD_AI_MAX_TOKENS`는 Claude와 OpenAI 답 하나의 길이, 곧 비용의 상한입니다. 연결 화면에서 연결한 것이 있으면 그쪽이 먼저이고, 그 화면의 키 칸도 같은 규칙으로 서비스를 골라 주고, 알 수 없으면 고르라고 하며, 바꿀 수 있습니다. 키는 점검하는 앱의 빌드와 실행에는 넘기지 않습니다. 변수는 [.env.example](.env.example)에 모두 적혀 있습니다. 키는 화면과 로그에 나오지 않고, Claude와 OpenAI 호출마다 토큰 수만 로그에 남습니다.

`screen-e2e-claude` 워크플로는 이것으로 Claude나 OpenAI API를 써서 실제 화면에서 AI 경로를 끝까지 돌립니다. 밤마다와 직접 실행할 때만 돌고, 기본은 그 서비스의 가장 싼 모델입니다. 저장소 시크릿 `AI_API_KEY`를 읽고, 없으면 건너뜁니다.

## PR마다 자동으로 점검하기

워크플로에 Action을 더합니다. PR이 올라오면 따로 입력하지 않아도 그 PR 브랜치와 합칠 대상 브랜치를 점검합니다.

```yaml
name: mergeguard
on:
  pull_request:

permissions:
  contents: read
  pull-requests: write   # 요약 댓글을 남기려면 필요하다

jobs:
  check:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5
        with:
          fetch-depth: 0   # 갈라지기 전 커밋이 필요하다
      - uses: mergeguard-dev/MergeGuard@v0.16.0
        with:
          language: ko     # 요약 댓글의 언어: en(기본) 또는 ko
```

대상 저장소에는 파일 두 개가 있어야 합니다. `mergeguard/adapter.json`(보낼 요청과 결과를 읽을 곳)과 `mergeguard/rules.json`(지켜야 할 규칙)입니다. 이 PC에서 이미 프로젝트를 준비했다면 `mergeguard export <프로젝트 ID> --workflow`가 두 파일과 이 워크플로를 저장소 폴더에 써 줍니다. 승인한 규칙만 들어갑니다. 프로젝트 화면의 "CI용 파일 받기"에서도 같은 파일을 받을 수 있습니다.

- 합친 결과에서만 규칙이 깨지면 그 PR의 검사가 실패하고, 네 버전의 실행 결과와 위반한 규칙이 PR 댓글로 남습니다.
- 규칙은 합칠 대상 브랜치에 있는 파일을 씁니다. PR이 규칙을 느슨하게 바꿔 스스로 통과할 수 없습니다.
- 검토를 거쳐 합쳐진 규칙 파일은 승인된 것으로 봅니다. CI에서 누가 눌러 줄 필요가 없습니다.
- 병합 큐를 쓰면 트리거에 `merge_group`을 더합니다. 큐에서 앞에 줄 선 PR들과 합친 결과로 점검합니다. 다른 열린 PR과도 점검하는 것은 따로 더하는 선택 job입니다. 둘 다 0.16.0부터이고, 자세한 것은 안내 문서에 있습니다.
- `on: pull_request`로 돌립니다. PR의 코드를 빌드하고 실행하므로 `pull_request_target`에서는 돌지 않습니다.
- `@v0.16.0`처럼 릴리스 태그로 고정해 부릅니다. 옮겨 가는 태그 `@v0`는 0.x의 가장 최근 릴리스를 따라가며, 0.11.1부터 있습니다. `@main`으로도 되지만 Action의 단계는 `main`의 것이고 설치하는 묶음은 `main`의 끝이 아니라 마지막 릴리스입니다. 소스에서 빌드하려면 `version: source`를 줍니다.

입력과 출력, 확인한 범위는 [docs/GITHUB-ACTION.md](docs/GITHUB-ACTION.md)에 있습니다.

## 범위와 주의

- 대상은 Spring Boot 프로젝트(Gradle Wrapper 또는 Maven)입니다. 여러 모듈 저장소는 맨 위에서 빌드하고 모듈 폴더에서 실행 jar를 찾습니다. 여럿이면 연결 파일의 `artifact`에 적습니다. 프로젝트가 저장소의 하위 폴더에 있으면 연결 파일 양식에서 그 폴더를 고릅니다(파일에는 `projectDir`로 적힙니다). 빌드나 실행이 실패하면 연결 시험이 다음 할 일(Java 판, 컴파일 오류, 팀 테스트, 의존성 받기, DB나 설정 없음)을 알려 줍니다. 점검하는 저장소의 코드는 바꾸지 않습니다.
- 점검 한 번에 입력을 여러 개(20개까지) 돌릴 수 있습니다. 통과는 넣은 입력에서 문제가 없었다는 뜻이고, 넣지 않은 입력까지 안전하다는 뜻은 아닙니다.
- MergeGuard는 승인된 규칙이 깨지는지를 확인합니다. 규칙으로 적지 않은 문제까지 찾아 주지는 않습니다.
- 규칙은 정해진 일곱 종류입니다. 일부 행만 보게 하는 조건(`where`, "결제된 주문만")을 붙일 수 있고, 두 표를 같은 대상끼리 견줄 수 있습니다(`compare`, "상품별 주문 수량의 합은 그 상품의 재고 이하"). 비율이나 날짜 수처럼 계산해서 나오는 값, 다른 표의 값으로 행을 거르는 조건, 같은 표의 다른 행을 가리키는 것, 시간에 따른 변화는 아직 규칙으로 적을 수 없습니다. 형식은 [docs/QUICKSTART.md](docs/QUICKSTART.md)에 있습니다.
- 브랜치에서 성공하던 요청이 합친 뒤에 거절되면(200이 403으로) "요청이 성공해야 함" 규칙이 있을 때 위반으로 판정합니다. 규칙이 없으면 알려 주고, 그 거절이 연결 파일의 `accept`에도 없고 정상이라고 확인한 적도 없으면 통과 대신 판단 보류로 둡니다.
- 재고보다 많은 주문처럼 입력이 원래 거절되는 요청은, 그 요청을 받은 버전이 모두 똑같이 거절했으면 점검을 멈추지 않고 끝까지 판정합니다. 결과에는 그 요청이 모든 버전에서 거절됐다는 알림과 앱의 답을 남깁니다. 버전마다 답이 다르거나 404, 5xx, 401(로그인 안 됨)이면 전처럼 환경 오류로 판단을 보류합니다.
- 팀 테스트 결과는 판정에 쓰지 않습니다. 다만 합친 결과에서만 팀 테스트가 실패하면 결과 화면과 터미널이 "문제 없음" 대신 "규칙 위반 없음, 확인 필요"라고 알립니다(판정과 종료 코드는 그대로입니다).
- 점검을 끝내지 못하면 이유를 나눠 알립니다. Docker가 꺼진 것과, Docker는 켜져 있는데 실행 이미지를 받지 못한 것(Docker Hub 내려받기 한도, 오프라인, 프록시)은 다른 안내가 나옵니다. 실행 이미지는 다이제스트로 고정해 두어 Intel과 Apple Silicon 어디서나 같은 판을 받습니다. `docker pull eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b`로 미리 받아 둘 수 있습니다.
- 앱은 바깥 네트워크가 없는 컨테이너에서 켭니다. 컨테이너 안에서는 관리자(root)가 아닌 계정으로 돌고, 리눅스 권한(capability)을 모두 뺐으며, 실행 중에 권한을 새로 얻지 못합니다(`--user`, `--cap-drop ALL`, `--security-opt no-new-privileges`, 읽기 전용 루트). 함께 띄우는 DB 컨테이너는 시작에 필요한 권한 다섯 가지만 남깁니다. 다만 빌드와 팀 테스트는 이 PC에서 그 저장소의 빌드 도구로 돕니다.
- 합성 데이터와 모의 알림만 씁니다. 실제 메일, 문자, 푸시는 보내지 않습니다.
- 서버는 이 PC에서 온 요청만 받습니다(`localhost`, `127.0.0.1`). 다른 사이트가 브라우저를 통해 보낸 요청은 거절하고, 키와 토큰을 다루는 요청은 MergeGuard 화면에서 보낸 것만 받습니다.
- AI 키와 GitHub 토큰은 이 PC의 파일에만 저장합니다. 응답, 기록, 로그에 남기지 않습니다.
- 평가 정답 자료, 비밀 값, 제출 문서는 이 저장소에 두지 않습니다.
- 화면 대부분과 명령 출력은 지금 한국어로만 되어 있습니다. 영어로 볼 수 있는 것은 이 README, 설치·빠른 시작·AI 연결·GitHub Action 문서, 메뉴와 처음 쓰는 방법과 도움말 화면(위쪽의 언어 단추), Action의 PR 댓글(`language: en`)입니다. 나머지 문서는 한국어뿐입니다.

## 소스에서 빌드와 테스트

위에 더해 Java 21과 Node 20 이상이 필요합니다.

```bash
server/bin/mergeguard start
```

실행기, 서버, 화면을 빌드해 켭니다. 브라우저에서 `http://127.0.0.1:8080`을 열면 됩니다.

테스트는 모듈마다 자기 폴더에서 돌립니다.

```bash
(cd backend && ./gradlew test)
(cd runner && ./gradlew test)
(cd inputgen && ./gradlew test)
(cd server && ./gradlew test)
(cd web && npm install && npm run fixtures && npm test)
```

오류 코드를 새로 만들면 `server/src/main/resources/guides.json`에 그 코드의 원인, 할 일, 바로 가기를 함께 적습니다. 화면과 터미널 명령이 이 파일 하나를 씁니다. 안내가 빠진 코드가 있으면 서버의 `GuidesTest`와 화면의 `guides.test.tsx`가 실패합니다.

Docker로 네 버전을 끝까지 돌려 보는 검증 스크립트는 `runner/verify-m2.sh`, `runner/verify-booking.sh`, `server/verify-server.sh`입니다. 실행 로그는 각 모듈의 `evidence/` 폴더에 남깁니다.

```mermaid
flowchart TB
    subgraph user["사용자"]
        WEB["web<br>결과 비교 화면"]
        PLUGIN["plugin<br>Claude Code 명령"]
    end
    SERVER["server<br>HTTP API, mergeguard 명령"]
    RUNNER["runner<br>네 버전 빌드와 실행"]
    BACKEND["backend<br>규칙 판정"]
    INPUTGEN["inputgen<br>입력 생성과 평가 집계"]
    REPO[("점검할 저장소<br>Docker 컨테이너")]

    WEB --> SERVER
    PLUGIN --> SERVER
    SERVER --> RUNNER
    RUNNER --> BACKEND
    RUNNER --> REPO
    INPUTGEN --> RUNNER
    INPUTGEN --> BACKEND
```

| 폴더 | 내용 |
|---|---|
| [backend/](backend) | 판정 모듈. 공지 알림, 실습실 예약, 사용자 정의 규칙 |
| [runner/](runner/README.md) | 네 버전을 빌드하고 실행해 관측값을 모으는 실행기 |
| [server/](server/README.md) | 화면과 플러그인이 부르는 HTTP API와 `mergeguard` 명령. API는 [server/API.md](server/API.md) |
| [web/](web/README.md) | 실행 결과를 비교하는 React 화면 |
| [inputgen/](inputgen/README.md) | AI 제안 입력 가져오기, 무작위 입력 생성, 방식별 일괄 실행과 집계 |
| [plugin/](plugin/mergeguard/README.md) | Claude Code 플러그인 |
| [lab/](lab) | 실험용 Spring Boot 저장소를 만드는 스크립트 |
| [examples/](examples/README.md), [prompts/](prompts) | 입력 스키마와 예시 입력, 입력 생성 요청문 |
| [docs/](docs) | 계획, 판정 계약, 평가 방법, 빠른 시작 |
| [records/](records), [runs/](runs) | AI 활용 기록, 결정 기록, 실행 기록과 화면 캡처 |
| [packaging/](packaging) | 설치 묶음, 설치 스크립트, GitHub Action이 쓰는 도구 |

판정 규칙은 `backend/` 한 곳에만 있습니다. 실행기와 서버는 규칙을 다시 구현하지 않고 가져다 씁니다.

기술은 Java 21, Spring Boot, Gradle, JUnit, React, TypeScript, Vite, Docker를 씁니다.

## 작업 규칙

`main`에는 직접 커밋하지 않습니다. `feature/server-repo-import`처럼 기능별 브랜치를 만들고 `feat(server): ...` 형식으로 커밋한 뒤 PR로 합칩니다. 자세한 규칙은 [CONTRIBUTING.md](CONTRIBUTING.md)에 있습니다.

진행 상황은 [STATUS.md](STATUS.md), Claude Code와 작업할 때의 기준은 [CLAUDE.md](CLAUDE.md)에 있습니다.

## 라이선스

[MIT 라이선스](LICENSE)로 배포합니다. 저작권 표시와 라이선스 글을 함께 두면 누구나 쓰고, 고치고, 다시 배포할 수 있습니다. 보증은 없습니다.

설치 묶음에는 Spring Boot, Jackson, React 같은 다른 사람의 라이브러리가 함께 들어 있고, 각자의 라이선스(대부분 Apache License 2.0과 MIT)를 따릅니다. 목록과 라이선스 원문은 묶음 안의 `THIRD_PARTY_NOTICES` 파일에 있습니다. 이 파일은 묶음을 만들 때 실제로 들어간 파일에서 읽어 만들고, 라이선스 표시를 확인하지 못한 라이브러리가 있으면 묶음을 만들지 않습니다.
