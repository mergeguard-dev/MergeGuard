# 내 프로젝트에서 MergeGuard 쓰기

[English](QUICKSTART.en.md) | 한국어

두 기능 브랜치를 합치기 전에, 함께 있을 때만 생기는 오류를 Claude Code와 찾는 순서다. 처음 연결에 시간이 들고, 그다음부터는 `/mergeguard:check` 한 줄이면 된다.

## 준비물

- Java 21, Git 2.38 이상, Docker(켜져 있어야 함). AI는 Claude Code나 "연결"에서 연결한 AI 가운데 하나가 있으면 되고, 없어도 연결 파일을 직접 쓰면 점검할 수 있다. 화면을 처음 빌드할 때만 Node 20 이상이 필요하다.
- 시험할 저장소: **Spring Boot 프로젝트(Gradle Wrapper 또는 Maven)**. 이 PC에 복제한 폴더를 등록하거나, 화면에서 `https://github.com/…` 주소로 불러온다(3번). 그 밖의 원격 주소는 받지 않는다. **저장소에 MergeGuard용 코드를 넣지 않아도 된다.**
- 앱은 컨테이너 안에서 바깥 네트워크 없이 돈다. DB가 필요한 앱은 연결 파일에 DB 컨테이너를 적어 함께 띄운다(3번). 외부 API(메일, 결제 등)가 있어야 켜지는 앱은 시험용 프로필에서 가짜 구현으로 바꿔야 한다. 빌드는 컨테이너 밖 이 PC에서 그 저장소의 빌드 도구로 돈다(Maven은 저장소의 `mvnw`, 없으면 PC의 `mvn`).

## 1. 서버 켜기

```bash
server/bin/mergeguard start
```

설치본([packaging/INSTALL.md](../packaging/INSTALL.md))을 쓴다면 이 문서의 `server/bin/mergeguard`를 `mergeguard`로 읽는다. 빌드는 하지 않고, 자료는 `server/` 아래가 아니라 `~/.mergeguard`에 둔다.

실행기, 서버, 화면을 빌드한 뒤 켜고, 브라우저에서 `http://127.0.0.1:8080`을 열면 화면이 나온다. 화면을 따로 켤 필요가 없다. Docker나 포트에 문제가 있으면 이유를 알려 준다. 이 터미널은 켜 둔다.

8080을 다른 프로그램이 쓰고 있으면 다른 포트로 켠다. 이때 다른 터미널에서 치는 `mergeguard` 명령과 Claude Code가 그 주소를 알도록 `MERGEGUARD_URL`도 맞춘다.

```bash
server/bin/mergeguard start --server.port=8081
```

```bash
export MERGEGUARD_URL=http://127.0.0.1:8081
```

어느 폴더에서든 쓰려면 셸 설정(`~/.zshrc` 등)에 한 줄을 더한다. 아래부터는 `mergeguard`라고만 적는다.

```bash
alias mergeguard="<MergeGuard 폴더>/server/bin/mergeguard"
```

화면 없이(서버, CI) AI를 쓰려면 켜기 전에 키를 환경 변수로 준다. 서비스는 키 모양으로 고르고(`sk-ant-…`는 Claude, `sk-proj-…`는 OpenAI), 그 밖의 모양이면 `MERGEGUARD_AI_PROVIDER`를 적어야 켜진다. 화면의 "연결"에서 연결한 것이 있으면 그쪽이 먼저다. 키는 점검하는 앱의 빌드와 실행에는 넘어가지 않는다.

```bash
export MERGEGUARD_AI_API_KEY=...                # Claude나 OpenAI 키
export MERGEGUARD_AI_MODEL=claude-haiku-5-5     # 선택. 비우면 서비스의 기본 모델
export MERGEGUARD_AI_MAX_TOKENS=16000           # 선택. 답 하나의 길이(비용) 상한
mergeguard start
```

변수는 [.env.example](../.env.example)에, 길마다 처음부터의 순서는 [AI-SETUP.ko.md](AI-SETUP.ko.md)에 있다.

## 2. Claude Code에 플러그인 설치

서버를 켠 다음 Claude Code에서 입력한다. 화면의 "프로젝트 추가"를 펼치면 이 PC의 경로가 채워진 명령을 복사할 수 있다.

```text
/plugin marketplace add <MergeGuard 폴더>/plugin
/plugin install mergeguard@mergeguard-local
```

GitHub 저장소에서 바로 설치할 수도 있다. 저장소 맨 위의 `.claude-plugin/marketplace.json`이 목록이다. 2026-12-22에 Claude Code 2.1.353으로 이 두 줄을 실제로 설치해 보았다.

```text
/plugin marketplace add mergeguard-dev/MergeGuard
/plugin install mergeguard@mergeguard
```

`/mcp`에 mergeguard가 connected로 보이면 된다. 서버를 나중에 켰다면 `/mcp`에서 다시 연결한다. 설치 없이 한 번만 써 보려면 `claude --plugin-dir <MergeGuard 폴더>/plugin/mergeguard`.

## 3. 저장소 연결

### 화면에서 GitHub 저장소 불러오기

서버를 켜고 첫 화면의 "GitHub 저장소 주소"에 `https://github.com/소유자/저장소`를 넣고 "불러오기"를 누른다. 서버가 이 PC의 `server/data/repos/<id>`(설치본은 `~/.mergeguard/data/repos/<id>`)로 받아 와 등록하고, 원격의 모든 브랜치를 고를 수 있게 한다. 저장소를 바꾸거나 어디로 올리지 않는다.

- 받는 곳은 GitHub(github.com)의 저장소뿐이다. 주소는 `github.com/소유자/저장소`, `git@github.com:소유자/저장소.git`, 브라우저 주소창에서 복사한 `…/tree/main`이나 `…/pull/12`처럼 적어도 소유자와 저장소 이름을 뽑아 받는다. 다른 곳의 저장소는 직접 복제한 뒤 아래의 `mergeguard register`로 등록한다.
- 비공개 저장소는 이 PC의 git에 로그인이 저장되어 있거나, 화면 위쪽 "연결"에서 GitHub 로그인을 했을 때 받는다(아래 "비공개 저장소: GitHub 로그인"). 화면에 토큰이나 비밀번호를 적는 칸은 없다.
- 불러오면 프로젝트 화면의 "점검 준비"가 남은 일을 순서대로 보여 준다: 연결 파일, 규칙, 점검. 화면에 나오는 명령을 Claude Code에 붙여 넣으면(`/mergeguard:setup <id>`) Claude가 소스와 두 브랜치를 읽어 연결 파일 초안을 쓰고, 한 브랜치를 띄워 시험하고, 지켜야 할 규칙 후보를 제안한다. 초안과 후보는 화면에 "AI 초안", "AI가 제안한 후보"로 표시되고, 사람이 읽고 승인해야 점검에 쓰인다. 이 길에서는 AI 작업을 사용자의 Claude Code가 한다. 서버가 AI를 부르는 것은 사용자가 "연결"에서 AI를 연결하고 화면에서 직접 맡겼을 때뿐이다.
- Claude Code가 없어도 된다. "연결"에서 AI를 연결해 두었으면 화면에서 바로 맡긴다. 플러그인 설치(2번)는 이 길에서는 필요 없다.
  1. "점검 준비"의 "앱에서 바로 준비하기"에서 두 브랜치를 고른다. 지켜야 할 것을 한 문장으로 적으면 그 문장이 첫 규칙의 요구사항이 된다.
  2. "AI에게 준비 맡기기"를 누른다. 서버가 소스를 읽어 연결한 AI에게 연결 파일 초안을 맡기고, 두 브랜치를 이 PC에서 실제로 빌드해 띄워 시험하고, 실패하면 그 출력을 AI에게 돌려줘 고치게 한다. 규칙 후보도 세 개까지 함께 낸다.
  3. 초안과 후보를 읽고 승인한다. 승인해야 점검에 쓰인다.
  - 누르기 전에 알 것 두 가지(버튼 바로 위에도 적혀 있다): AI 호출은 네 번까지이고 유료 서비스면 그만큼 요금이 나갈 수 있다. 시험은 사람이 읽기 전의 AI 초안으로 그 저장소의 앱을 띄우는 것이므로 믿을 수 있는 저장소에서만 누른다.
  - AI로 나가는 것: 두 브랜치가 바꾼 소스 파일, 컨트롤러와 거기서 이름을 부르는 클래스, `application*.yml`·`.properties`(이름에 password, secret, token, key 등이 든 값은 `***`로 가림), 빌드 파일. 합쳐 15만 자까지이고 넘는 파일은 보내지 않는다. 이 PC의 모델을 연결했으면 밖으로 나가지 않는다.
  - 연결 시험은 그 저장소의 빌드와 팀 테스트를 이 PC에서 돌린다(아래 `runTests` 주의 참고). 브랜치마다 한 번씩, 고칠 때마다 다시 한다.
  - 사람이 쓰거나 승인한 연결 파일이 있으면 덮어쓰지 않는다. 작은 모델은 형식에 맞는 연결 파일을 못 쓸 수 있고, 그때는 실패로 끝나며 뼈대는 그대로다.
- 저장소에 `mergeguard/adapter.json`이 있으면 그것을 쓴다. 없으면 소스에서 JSON API 주소를 찾아 뼈대를 `server/projects/<id>/adapter.json`에 만든다. 뼈대는 요청 본문과 예시 입력이 비어 있어 그대로는 점검할 수 없고, 프로젝트 화면이 그렇게 알려 준다. AI 없이 채우려면 프로젝트 화면 1단계의 "화면에서 직접 쓰기"를 연다. 양식이다. "저장소에서 찾은 주소"에는 모든 브랜치의 소스에서 찾은 주소가 나온다(한쪽 브랜치에만 있는 주소도 나오고, 어느 브랜치에 있는지 적혀 있다). "요청으로 넣기"를 누르면 본문 칸이 요청 타입의 필드로 채워지고, 같은 이름의 입력 값과 예시가 만들어지고, 한쪽에만 있는 주소면 기능 구분(features)도 함께 들어간다. 뼈대의 빈 본문은 "빈 본문 채우기"로 한 번에 채운다. 예시 값과 순서를 고친 뒤 "저장"을 누른다. 입력 형식(inputSchema)과 예시 입력(exampleInput)은 양식이 만든다. 로그인 머리글이나 함께 띄울 DB처럼 양식에 없는 항목은 그 아래 "JSON으로 직접 고치기"에서 아래 표를 보고 적는다. 양식은 그 항목들을 건드리지 않는다. 형식이 틀리면 저장하지 않고 틀린 곳을 하나씩 알려 주고, 저장하면 직접 쓴 파일이 되어 따로 승인하지 않아도 점검에 쓴다. 저장한 뒤에는 같은 자리의 "이 브랜치로 연결 시험"으로 한 브랜치를 실제로 띄워 예시 입력을 보내 볼 수 있다(AI를 부르지 않고, 저장소의 빌드가 이 PC에서 돈다). 그 파일을 편집기로 직접 고치거나, 받아 둔 폴더에서 Claude Code를 열어 `/mergeguard:setup`을 써도 된다. 고치면 프로젝트 화면에 바로 반영된다.
- 새 브랜치나 커밋이 올라오면 프로젝트 화면의 "GitHub에서 다시 받기"를 누른다. 받아 둔 폴더에서 직접 고친 파일이 있으면 덮어쓰지 않고 멈춘다.
- 받기는 코드를 실행하지 않는다. 빌드와 실행은 연결 시험이나 점검을 시작할 때 일어난다(아래 `runTests` 주의 참고).

첫 화면에는 내 저장소만 나온다. 예제는 "예제로 써 보기" 버튼으로 들어간다. 설치본은 처음 켤 때 공지 알림과 실습실 예약 예제를 풀어 두고, 소스 폴더에서는 `lab/` 스크립트로 만든 실험 저장소가 나온다.

### 이 PC에 있는 저장소 등록하기

내 저장소에서 Claude Code를 열고 `/mergeguard:setup`을 입력한다. Claude가 API와 두 브랜치를 읽어 연결 파일을 쓰고, 등록하고, 한 브랜치를 실제로 띄워 연결을 확인한다. 직접 써도 된다.

Claude Code 없이 시작한다면 저장소 폴더에서 뼈대부터 만든다. 소스에서 JSON API 주소(`@RestController`의 `@GetMapping` 등)를 찾아 `mergeguard/adapter.json`을 쓰고, 고칠 곳을 알려 준다. 소스를 글자로만 읽고 빌드하거나 실행하지 않으며, 이미 파일이 있으면 덮어쓰지 않는다. 뼈대의 요청 본문과 예시 입력은 비어 있으니 아래 표를 보고 채운다.

```bash
mergeguard init
```

### 연결 파일 `adapter.json`

네 버전에 똑같이 보낼 요청과, 결과로 읽을 주소를 적는다. 앱이 원래 가진 API만 쓴다. 저장소 안 `mergeguard/adapter.json`에 두거나, 저장소 밖에 두고 등록할 때 `--adapter`로 알려 준다. 전체 예시는 `lab/stockroom-src/mergeguard/adapter.json`(MergeGuard 코드가 전혀 없는 재고 주문 서비스).

| 필드 | 뜻 |
|---|---|
| `schemaVersion` | 1 |
| `features[]` | 기능 이름과, 그 기능이 있는 버전에만 있는 소스 파일. `{"name":"CANCEL","whenFile":"src/main/java/…/CancelController.java"}`. 버전마다 이 파일이 있는지로 기능 유무를 정한다 |
| `features[].whenText` | 새 파일 없이 기존 파일에 메서드나 주소를 더한 기능일 때 쓴다. 그 파일에 이 글자가 있는 버전에서만 기능이 켜진 것으로 본다. `{"name":"LOST","whenFile":"src/main/java/…/LoanController.java","whenText":"/{id}/lost"}` |
| `steps[]` | 순서대로 보낼 요청. `name`, `method`, `path`, `body`. `feature`를 적으면 그 기능이 있는 버전에만 보낸다 |
| `steps[].forEach` | `"$orders"`처럼 입력 배열을 적으면 항목마다 한 번. `"$item.id"`, 경로에서는 `{item.id}`로 쓴다 |
| `steps[].accept` | 거절돼도 되는 요청의 4xx(404 제외). 2xx는 늘 정상이고 5xx는 늘 실행 실패다. 브랜치에서 되던 요청이 합친 결과에서만 거절됐다면 여기에 적지 말고 `succeeds` 규칙으로 정한다(4번) |
| `observe[]` | 관측 표 이름과 읽을 GET 주소. 응답은 행의 배열이어야 한다. `{"content":[…]}`처럼 감싸져 있으면 `rowsAt: "content"`로 배열 위치를 적는다. 한 행이 대상 하나, 값은 숫자·문자열·참거짓 |
| `inputSchema` | 입력 `values`의 JSON Schema. AI가 낸 입력도 이걸로 검사한다 |
| `exampleInput` | 예시 입력. 등록과 연결 시험에 쓴다 |
| `readyPath` | 앱이 켜졌는지 볼 GET 주소. 빼면 첫 관측 주소를 쓴다(2xx가 올 때까지 기다린다) |
| `profile` | 켤 Spring 프로필(선택) |
| `runTests` | `false`면 빌드에서 팀 테스트를 건너뛴다. 기본은 실행. 빌드와 팀 테스트는 컨테이너 안이 아니라 이 PC에서 그 저장소의 빌드 도구로 돈다. 테스트가 Docker 이미지를 받거나(Testcontainers 등) 외부 서비스에 접속하면 그대로 일어나므로, 원치 않으면 `false`로 둔다 |
| `buildSeconds` | 버전 하나의 빌드 제한(60~1800초) |
| `projectDir` | 프로젝트가 저장소의 하위 폴더에 있을 때 그 폴더(예: `complete`, `services/order`). 빌드와 실행 jar 찾기, 팀 테스트 결과 읽기를 이 폴더에서 한다. `artifact`도 이 폴더 기준으로 적는다. `features`의 `whenFile`만은 지금처럼 저장소 맨 위에서 시작하는 경로로 적는다. 네 버전 모두 같은 폴더여야 한다 |
| `buildParallel` | 함께 빌드할 버전 수(1~4, 기본 2). 요청 실행과 관측은 언제나 한 버전씩 한다. PC 메모리가 모자라면 1 |
| `artifact` | 실행 jar 경로. 빼면 맨 위의 `build/libs` 또는 `target`에서 하나를 찾는다. 거기 없으면(여러 모듈 저장소) 두 단계 아래 모듈 폴더에서 찾고, 여럿이면 Spring Boot로 묶인 jar가 하나뿐일 때 그것을 쓴다. 못 정하면 연결 시험이 찾은 jar 목록을 보여 준다 |
| `headers` | 모든 요청에 붙일 헤더. `{"Authorization": "Bearer {saved.token}"}`처럼 앞 단계가 저장한 값을 쓸 수 있다 |
| `steps[].save` | 응답 JSON에서 꺼내 둘 값. `{"token": "data.accessToken"}`. 뒤 단계의 경로 `{saved.token}`, 본문 `"$saved.token"`, 헤더에서 쓴다 |
| `steps[].saveKey` | 반복 단계에서 항목마다 따로 저장할 때의 열쇠. `"saveKey": "$item.ref"`. 뒤에서는 `{saved.orderId[item]}`, `"$saved.orderId[item.ref]"`처럼 열쇠를 붙여 고른다 |
| `steps[].headers` | 그 요청에만 붙일 헤더 |
| `env` | 앱을 켤 때 줄 환경변수. `{"DB_URL": "jdbc:postgresql://db:5432/app"}` |
| `services[]` | 앱과 함께 띄울 컨테이너. `{"name": "db", "image": "postgres:16-alpine", "port": 5432, "env": {…}}` |

버전마다 새 컨테이너에서 빈 상태로 켜므로 초기화 주소가 없어도 된다. 앱이 시작할 때 넣는 기본 데이터가 있으면 네 버전에 똑같이 들어간다.

**서버가 ID를 만들어 주는 API.** 주문을 만들면 서버가 번호를 정하고 뒤 요청이 그 번호를 써야 하는 경우, 입력에는 내가 붙인 이름(`ref`)을 적고 `saveKey`로 번호를 이름별로 저장한다.

```json
{"name": "order", "method": "POST", "path": "/api/orders", "forEach": "$orders",
 "body": {"qty": "$item.qty"}, "save": {"orderId": "id"}, "saveKey": "$item.ref"},
{"name": "cancel", "method": "POST", "path": "/api/orders/{saved.orderId[item]}/cancel", "forEach": "$cancels"}
```

입력이 `{"orders": [{"ref": "A", "qty": 1}, {"ref": "B", "qty": 2}], "cancels": ["B"]}`이면 취소 요청은 B 주문이 받은 번호로 간다. 버전마다 번호가 달라도 규칙은 관측한 표의 값으로 판정하므로, 번호 자체를 규칙의 대상(`subject`)으로 쓰면 버전 사이 비교가 어긋날 수 있다. 상품 코드처럼 입력이 정한 값을 대상으로 삼는다.

**로그인이 필요한 API.** 로그인 요청을 첫 단계로 적고 `save`로 토큰을 꺼낸 뒤 `headers`에 쓴다. 로그인 전 요청에는 그 헤더가 빠진다. 세션 쿠키로 로그인하는 앱은 쿠키를 자동으로 이어 보내므로 로그인 단계만 적으면 된다. 저장한 값은 실행 기록에 남기지 않는다. 계정과 비밀번호는 시험용 값만 적는다(연결 파일은 실행 기록에 그대로 복사된다). 전체 예시는 `lab/stockroom-src/mergeguard/adapter-auth-db.json`.

```json
"steps": [
  {"name": "로그인", "method": "POST", "path": "/login",
   "body": {"user": "tester", "password": "test-only"}, "save": {"token": "data.accessToken"}}
],
"headers": {"Authorization": "Bearer {saved.token}"}
```

**DB가 있어야 켜지는 앱.** `services`에 DB 이미지를 적으면 버전마다 새 DB 컨테이너를 앱과 같은 전용 네트워크에 띄운다. 이 네트워크는 바깥으로 나가지 못한다. 앱은 `name`을 호스트 이름으로 접속하고, 접속 정보는 `env`로 준다. `port`를 적으면 그 포트가 열린 뒤에 앱을 켠다. MergeGuard는 이미지를 내려받지 않는다. 없으면 `docker pull <이미지>`를 직접 실행한다. 서비스는 3개까지, Docker 격리에서만 된다. 버전마다 빈 DB에서 시작하므로 스키마는 앱이 켜질 때 만들어야 한다(Flyway, `schema.sql` 등).

```json
"env": {"DB_URL": "jdbc:postgresql://db:5432/app", "DB_USER": "app", "DB_PASSWORD": "test-only"},
"services": [{"name": "db", "image": "postgres:16-alpine", "port": 5432,
              "env": {"POSTGRES_DB": "app", "POSTGRES_USER": "app", "POSTGRES_PASSWORD": "test-only"}}]
```

**앱 안에 연결 코드를 두는 방식(선택).** 기능 유무를 파일로 구분하기 어렵거나, 관측할 값을 내주는 API가 없으면 `mergeguard` 프로필에서만 켜지는 컨트롤러를 공통 조상에 두고 `featuresPath`(`{"features":["COUPON"]}` 응답), `resetPath`, `resetBody`를 적는다. `features[]`와 `featuresPath`는 함께 쓰지 않는다. 예시는 `lab/shop-lab-src/`.

### 등록과 연결 시험

저장소 폴더에서 실행한다. ID는 폴더 이름에서 정해지고, 다르게 하려면 `mergeguard register <ID> <폴더>`로 적는다.

```bash
mergeguard register
```

연결 파일이 저장소 밖에 있으면 처음 한 번 `--adapter <경로>`를 붙인다. 파일을 고쳤으면 같은 명령으로 다시 등록한다. 무엇이 빠졌는지는 `mergeguard doctor <ID>`가 알려 준다.

네 버전을 돌리기 전에, 한 브랜치만 빌드해 띄우고 예시 입력을 보내 연결이 맞는지 본다. 30초쯤 걸린다.

```bash
mergeguard try <ID> feature/cancel-order
```

요청마다 응답 코드, 관측한 행, 빌드와 실행 시간이 나온다. 실패하면 어느 요청이 어떤 응답으로 막혔는지와 로그 끝부분을 보여 준다.

## 4. 규칙 정하기

```text
/mergeguard:rules my-shop 쿠폰과 포인트를 함께 써도 결제 금액은 0원보다 작아지면 안 된다
```

Claude가 초안을 만들면, 사람이 읽고 승인한 것만 판정에 쓰인다. 화면에서 승인하거나 직접 연 터미널에서 승인한다. 규칙을 직접 쓰려면 파일로 만들어 초안으로 넣는다(승인은 똑같이 따로 한다).

AI 없이 화면에서 쓰려면 프로젝트 화면의 "지켜야 할 규칙"에 있는 "양식으로 규칙 쓰기"를 연다. 지켜야 할 것을 한 문장으로 적고, 종류(각 행의 값 비교, 중복 없음, 묶어서 개수·합계 비교, 입력의 대상마다 행 수 비교, 구간 겹침 없음, 요청이 성공해야 함)와 표(요청이 성공해야 함은 표 대신 연결 파일의 요청)를 고르고, 종류에 맞는 칸을 채워 "규칙 초안 넣기"를 누른다. 서버가 규칙을 읽어 만든 "검사 방법" 문장이 목록에 나오고, 그 문장이 뜻한 것과 맞는지 읽은 뒤 승인한다. 칸마다 쓸 필드 이름은 연결 시험 출력의 행에서 볼 수 있다. `whenFeature`처럼 양식에 없는 항목은 아래처럼 파일로 넣는다.

```json
{"requirement": "쿠폰과 포인트를 함께 써도 결제 금액은 0원보다 작아지면 안 된다",
 "rule": {"id": "PAYABLE_NOT_NEGATIVE", "title": "결제 금액은 음수가 될 수 없다", "type": "each",
          "table": "orders", "subject": ["id"], "field": "payable", "op": ">=", "right": 0}}
```

```bash
mergeguard draft-rule my-shop rule.json
```

```bash
mergeguard approve-rule my-shop PAYABLE_NOT_NEGATIVE
```

잘못 승인했거나 내용이 틀린 규칙은 프로젝트 화면의 규칙 목록에서 바로잡는다. "승인 취소"(거절한 규칙은 "거절 취소")는 규칙을 초안으로 되돌려 판정에서 뺀다. "고치기"는 그 규칙을 양식에 채워 주고, 다시 넣으면 같은 id의 초안으로 바뀐다(승인했던 규칙이면 다시 승인해야 한다). "지우기"는 목록에서 없앤다. 취소한 결정과 고치기 전 내용은 규칙의 "지난 기록"에, 지운 규칙은 프로젝트 폴더의 `rules-removed.json`에 남는다.

| 종류 | 예 |
|---|---|
| `unique` | 같은 학생에게 같은 알림이 두 번 없다 |
| `each` | 모든 주문의 결제 금액은 0 이상이다. 오른쪽 값에 `"$stock"`처럼 입력값을 쓸 수 있다 |
| `group` | 상품별 예약 수량 합은 재고 이하다 |
| `perInput` | 입력한 주문마다 결제 기록이 정확히 하나다 |
| `noOverlap` | 같은 방의 예약 시간은 겹치지 않는다 |
| `succeeds` | 읽기 전용 사용자도 지표를 조회할 수 있다. 연결 파일의 요청 하나(`step`)가 보낼 때마다 성공(2xx)해야 한다 |

**합친 뒤 거절되는 요청 잡기.** 한 브랜치가 권한이나 조건을 좁히고 다른 브랜치가 새 주소를 더하면, 각각은 멀쩡한데 합친 뒤에만 403이 날 수 있다. 저장된 값은 그대로라 표를 보는 규칙으로는 드러나지 않는다. `succeeds`는 표 대신 `steps[].name`을 적는다.

```json
{"requirement": "읽기 전용 사용자도 지표를 조회할 수 있다",
 "rule": {"id": "READER_CAN_QUERY", "title": "읽기 전용 사용자도 지표를 조회할 수 있다",
          "type": "succeeds", "step": "읽기 전용 사용자가 지표 조회"}}
```

- 404를 뺀 4xx를 받으면 위반이다. 그 단계의 `accept`에 적힌 코드라도 위반으로 본다. 404와 5xx는 앱의 고장이나 틀린 주소일 수 있어 위반이라고 하지 않고 판단 보류로 남긴다.
- 한쪽 브랜치에만 있는 요청이면 `features`와 그 단계의 `feature`를 적는다. 그 기능이 없는 버전에는 보내지 않으므로 그 버전의 응답을 위반으로 세지 않는다. 적지 않으면 BASE의 거절 때문에 "합치기 전부터 있던 문제"로 나올 수 있다.
- `forEach`로 여러 번 보내는 요청은 몇 번째인지까지 따로 본다(`주문 #2`).
- 거절된 요청이 돌려줬어야 할 값(`save`)을 뒤 요청이 쓰면 실행이 거기서 멈춘다. 이때는 위반이 아니라 판단 보류이고, 이유에 먼저 거절된 요청이 함께 나온다.
- 규칙이 없어도, 브랜치에서 성공하던 요청이 합친 결과에서 성공하지 못하면 결과 화면과 터미널이 알려 준다.
- 그 거절(404를 뺀 4xx)이 `accept`에도 없으면 남은 요청과 관측을 끝까지 이어 간다. 다른 규칙의 위반이 나오면 위반이고, 나오지 않으면 통과가 아니라 판단 보류(`REFUSED_AFTER_MERGE`)다. 거절된 요청이 남겼어야 할 결과를 기대하는 규칙도 이때 위반(`MERGE_ONLY`)으로 나올 수 있다. 거절이 정상이어도, 그렇다고 확인해도 그 위반은 사라지지 않으므로, 이때는 그 규칙이 거절된 경우까지 맞는지 본다. 성공해야 하는 요청이면 `succeeds` 규칙을 승인하고, 정상이면 아래처럼 확인한 뒤 다시 점검한다. `accept`에 적어 둔 거절은 알리기만 하고 판정과 종료 코드를 바꾸지 않는다.

**그 거절이 정상일 때.** 이미 취소한 주문의 확정이 409로 거절되는 것처럼 합친 뒤의 거절이 맞을 수도 있다. 그러면 결과 화면의 "요청이 거절되는 게 정상인가요?"를 펴고 이유를 적어 확인한다. 화면이 없으면(CI 등) 점검 출력에 나온 JSON의 빈 `requirement`와 `title`에 이유를 적어 `draft-rule`로 넣고 승인한다. 규칙 목록에 `refusalExpected`로 남고, 규칙처럼 승인을 취소하거나 지울 수 있다.

```json
{"requirement": "취소한 주문은 확정할 수 없다",
 "rule": {"id": "REFUSAL_OK_5201B99E", "title": "취소한 주문은 확정할 수 없다", "type": "refusalExpected", "step": "확정",
          "seen": {"case": "stock-example", "setup": "1f0c…(16자리)", "a": "feature/cancel-order", "b": "feature/deferred-stock",
                   "responses": {"BASE": "SKIPPED", "A": "SKIPPED", "B": "200", "MERGED": "409"},
                   "commits": {"A": "16d78fe…", "B": "609504c…"}}}}
```

- 다음 점검부터 결과가 "문제 없음"으로 나오고, 그 아래에 "확인한 거절"과 적어 둔 이유가 함께 나온다. 거절 자체를 숨기지는 않는다.
- **똑같은 상황에만 쓰인다.** 요청, 입력 값, 연결 파일(`setup`은 이 둘의 지문이다), 두 브랜치의 이름, 네 버전의 응답이 모두 같아야 한다. 하나라도 달라지면 다시 "확인 필요"로 알린다. 여러 번 보내는 요청은 몇 번째가 거절됐는지까지 본다. 두 브랜치의 순서만 바뀐 것은 같은 상황으로 본다.
- 커밋은 비교하지 않는다. 브랜치에 새 커밋이 들어와도 위의 것이 모두 같으면 확인한 거절로 남고, 코드가 바뀌었으면 "확인한 뒤 코드가 바뀌었습니다"와 그 브랜치 이름을 함께 적는다. `commits`는 이 비교에만 쓴다. 거절된 이유(응답 본문)는 비교하지 않으므로, 이 말이 나오면 이유가 그대로인지 직접 확인한다. 저장소 맨 위 `mergeguard/` 폴더의 JSON(규칙, 연결 파일, 입력)만 바뀌었으면 이 말을 내지 않으므로, 확인한 기록을 대상 브랜치에 넣은 것만으로는 나오지 않는다. 확인할 때의 커밋을 찾을 수 없으면(얕은 복제, 강제 푸시) 바뀌었는지 알 수 없어 나온다.
- 404와 5xx, 끝나지 않은 점검, `succeeds` 규칙이 보는 요청은 정상으로 확인할 수 없다. 판정에는 쓰지 않으므로 이것만 승인해서는 점검할 수 없다.

판정에 쓰는 이 여섯으로 표현할 수 없는 요구사항(여러 표 비교, 시간에 따른 변화 등)은 아직 판정하지 못한다.

## 5. 합치기 전에 확인

점검하는 길은 셋이다. 어느 길이든 네 버전을 실제로 돌리고 판정하는 것은 실행기이고, 실행 한 번에 보통 1~3분 걸린다.

### Claude Code로

```text
/mergeguard:check feature/coupon feature/point
```

1. Claude가 두 변경을 읽고 시험할 입력을 제안한다.
2. 네 버전을 실행해 결과와 원인을 설명한다.
3. 수정안이 나오면 diff를 읽고 결정한다. 채택은 직접 연 터미널에서 한다.

   ```bash
   mergeguard approve <분석 ID> <제안 ID>
   ```

4. 채택하면 `mergeguard/fix-…` 브랜치가 새로 생긴다. Claude에게 "채택했어"라고 하면 같은 입력으로 다시 검증한다. 기존 브랜치는 바뀌지 않는다. 병합과 푸시는 직접 한다.

Cursor, VS Code(Copilot), Gemini CLI, Codex처럼 MCP를 쓰는 다른 도구에서 쓰는 법은 [다른 AI 도구에서 MergeGuard 쓰기](MCP-CLIENTS.md)에 있다.

### 화면에서 (AI 없이도 된다)

1. 화면의 "병합 전 점검"에서 두 브랜치를 고른다.
2. "시험 상황 자동으로 만들기"를 누른다. 서버가 두 브랜치의 변경과 입력 형식을 읽어, 같은 대상을 함께 건드리는 상황과 값이 서로 맞닿는 상황을 먼저 만든다. AI를 쓰지 않으며 화면에도 그렇게 표시된다.
3. 만든 상황을 읽고 실행한다. 하나씩 "이 상황으로 점검"을 누르거나, "아직 점검하지 않은 상황 N개 모두 점검"으로 한 번에 맡긴다. 한 번에 맡기면 차례로 하나씩 돌고, 같은 화면의 표에 상황별 결과(위반, 문제 없음, 진행 중)가 모인다.

이 길은 코드의 뜻을 읽지 못하므로 원인 설명과 수정안은 나오지 않는다. AI를 연결해 두었으면(아래 "AI 연결") 같은 화면에 "연결한 AI에게 맡기기"가 생긴다.

### 터미널에서

서버가 켜져 있어야 한다. 입력을 빼면 연결 파일의 예시 입력을 쓴다.

```bash
mergeguard check my-shop feature/coupon feature/point --input case.json
```

종료 코드로 결과를 알 수 있어 스크립트에서 쓸 수 있다.

| 종료 코드 | 뜻 |
|---|---|
| 0 | 문제 없음 |
| 1 | 규칙 위반 |
| 2 | Git 충돌 |
| 3 | 판정 보류나 시작 실패 |

위반이 나와 고친 브랜치를 만들었다면 같은 입력으로 함께 돌려 본다. 위반이 모두 사라졌으면 종료 코드 0, 남았거나 새로 생겼으면 1이다.

```bash
mergeguard check my-shop feature/coupon feature/point --input case.json --fixed fix/coupon-point
```

## AI 연결 (선택)

AI가 없어도 위의 모든 단계를 끝낼 수 있다. 연결하면 연결 파일 초안, 규칙 후보, 시험 입력을 AI가 대신 써 준다. 길마다 처음부터의 순서(키 만들기, 끊기까지)는 [AI-SETUP.ko.md](AI-SETUP.ko.md)에 있고, 여기에는 고르는 데 필요한 것만 적는다.

화면 위쪽 "연결"을 열면 위에서부터 이 순서로 나온다.

| 길 | 이럴 때 | 하는 일 |
|---|---|---|
| 무료 모델 설치하고 연결 | 가진 AI가 없을 때 | 버튼 하나. 계정과 키가 필요 없고 변경 내용이 이 PC 밖으로 나가지 않는다 |
| Claude Code로 쓰기 | Claude Code를 쓰거나 쓸 수 있을 때 | 이 PC에 Claude Code가 있는지 보고 쓰는 순서(없으면 설치와 로그인 순서)를 보여 준다. MergeGuard는 Claude 로그인을 받거나 대신 쓰지 않는다 |
| OpenRouter 계정으로 로그인 | OpenRouter 계정이 있을 때 | "로그인해서 연결"을 누르면 로그인 페이지를 거쳐 돌아온다 |
| 고급: API 키로 직접 연결 | Anthropic(Claude), OpenAI, Gemini 키가 있거나 OpenAI와 같은 형식을 받는 다른 주소를 쓸 때 | 펼쳐서 키를 넣는다 |

연결한 뒤에 달라지는 것:

- "병합 전 점검"에 "연결한 AI에게 맡기기"가 생긴다. 누르면 입력 형식, 승인한 규칙, 두 브랜치의 변경 내용이 그 서비스로 전송되고, 요금은 그 서비스의 내 계정에서 나간다. 이 PC의 무료 모델이면 밖으로 나가지 않는다.
- AI가 만든 입력은 형식 검사를 거쳐 제안으로 붙는다. 틀린 것은 이유와 함께 표시되고 실행되지 않는다.
- 키는 이 PC의 데이터 폴더(`ai.json`, 소유자만 읽기)에만 저장되고 화면에 다시 나오지 않는다.
- 다른 AI가 이미 연결돼 있으면 바꾸기 전에 묻는다. 바꾸면 있던 연결과 저장된 키는 지워진다. 이 PC의 무료 모델끼리 바꿀 때는 지워지는 키가 없어 묻지 않는다.

### 무료 모델을 쓸 때

1. "연결"에서 "무료 모델 설치하고 연결"을 누른다.
2. Ollama가 없는 PC에서는 설치본이 Ollama 릴리스 파일(윈도우 약 1.8GB, 맥 약 0.2GB, 리눅스 약 1.8GB)을 작업 폴더의 `data/ollama`에 받아 풀고, 이 PC 안의 주소로만 듣게 켠다. 시스템에 설치하지 않으며, 받는 파일은 판과 sha256이 코드에 적힌 것과 같을 때만 쓴다.
3. 모델 `qwen2.5-coder:1.5b`(986MB, Apache 2.0 라이선스)를 받아 연결한다.

- 리눅스는 압축을 풀 `zstd`가 있어야 한다(`sudo apt install zstd` 등. 없으면 연결 화면이 이 명령을 보여 주고, 설치한 뒤 "다시 확인"을 누르면 단추가 생긴다). zstd가 없는 리눅스이거나 소스 폴더에서 켰으면 [Ollama](https://ollama.com/download)를 직접 설치해 켠 뒤 누른다.
- 연결 화면의 "받을 모델"에서 더 큰 `qwen2.5-coder:7b`(약 4.7GB, Apache 2.0 라이선스)를 고를 수 있다.
- 그 밖의 모델을 직접 받아 쓰려면 서버를 켤 때 `MERGEGUARD_LOCAL_MODEL`에 모델 이름을 적는다. 라이선스는 받는 사람이 확인한다.
- AI 요청은 기본으로 5분을 기다린다. 더 기다리려면 `MERGEGUARD_AI_TIMEOUT`에 시간(예: `20m`, `90s`)을 적거나 `mergeguard start --mergeguard.ai-timeout=20m`처럼 켠다. 단위(ms, s, m, h)를 꼭 붙이고 1초에서 2시간 사이로 적는다. 아니면 서버가 켜지지 않고 이유를 알린다.
- 기다리기를 그만둬도 이 PC의 모델(Ollama)은 그 요청을 끝까지 계산하므로 잠시 바쁠 수 있다.

### 무료 모델의 한계와 잰 값

작은 모델이라 제안이 서툴다. **설명은 믿지 말고 입력 값만 보고 실행할지 정한다.** 제대로 된 제안이 필요하면 큰 서비스를 연결하거나 Claude Code를 쓴다.

| 모델 | 크기와 라이선스 | 잰 결과 |
|---|---|---|
| `qwen2.5-coder:1.5b` (기본) | 986MB, Apache 2.0 | 같은 예제로 다섯 번 돌려 보니 쓸 수 있는 형식의 제안이 한 번에 0~2개였고, 두 변경이 부딪히는 입력은 한 번도 내지 못했다. 설명이 영어로 나오고 변경에 없는 내용을 지어냈다. 도는 동안 메모리를 1.2GB쯤 쓴다(Ollama가 보여 준 값, GPU 없는 리눅스에서 잰 한 번의 결과) |
| `qwen2.5-coder:3b` | 1.9GB, 비상업 연구용(Qwen Research License) | 형식은 더 잘 맞췄지만 마찬가지로 부딪히는 입력을 내지 못했고 두 배쯤 느렸다. 라이선스 때문에 기본으로 받지 않는다 |
| `qwen2.5-coder:7b` | 약 4.7GB, Apache 2.0 | 작은 모델보다 느려서 그래픽 카드 없는 리눅스에서는 요청 하나가 5분을 넘겼다 |

## 비공개 저장소: GitHub 로그인

공개 저장소이거나 이 PC의 git이 이미 로그인돼 있으면 필요 없다.

1. "연결"에서 GitHub 로그인을 누른다.
2. 화면에 나온 코드를 github.com/login/device 에 넣고 허락한다.
3. 화면으로 돌아오면 로그인이 끝나 있다.

토큰은 이 PC에만 저장되고, 저장소를 받아 오고 새로 고치는 데에만 쓴다.

### PR마다 자동으로 점검하기

여기까지 됐으면 같은 연결 파일과 승인한 규칙으로 GitHub Actions에서 PR마다 점검할 수 있다. 아래 명령이 저장소 폴더에 `mergeguard/adapter.json`, `mergeguard/rules.json`(승인한 규칙만), `.github/workflows/mergeguard.yml`을 쓴다. 커밋과 푸시는 직접 한다. 화면에서는 프로젝트 페이지의 "CI용 파일 받기"에서 같은 파일을 받는다. 자세한 것은 [GITHUB-ACTION.md](GITHUB-ACTION.md).

```bash
mergeguard export my-shop --workflow
```

## 예시로 먼저 해 보기

```bash
lab/build-shop-lab.sh ../MergeGuard-lab/shop-lab
```

```bash
server/bin/mergeguard register shop-lab ../MergeGuard-lab/shop-lab --adapter lab/shop-lab-src/mergeguard/adapter.json --example
```

`--example`을 붙이면 화면의 "예제로 써 보기" 쪽에 나온다. 빼면 내 저장소 쪽에 나온다.

쿠폰과 포인트 기능이 각자 테스트를 통과하지만 합치면 결제 금액이 음수가 될 수 있는 작은 쇼핑몰이다.

두 명령은 서버가 켜져 있어도 된다. 서버는 프로젝트 목록을 요청마다 다시 읽으므로 재시작하지 않아도 보인다. 등록은 저장소의 절대 경로를 기억한다. MergeGuard 폴더를 옮겼거나 다른 PC에서 받아 화면에 "사용할 수 없음"으로 보이면 위 `register`를 다시 실행한다(예전 경로에 저장소가 없으면 새 경로로 바꿔 준다).

## AI와 사람의 역할

| AI가 하는 일 | 기계가 확인하는 일 | 사람이 하는 일 |
|---|---|---|
| 변경 요약, 만나는 지점 | 인용한 코드가 그 커밋에 있는지 | |
| 입력 제안 | 스키마, 중복, 실행과 판정 | 채택·수정·기각 |
| 원인 설명 | 관측 건수가 기록과 같은지 | |
| 수정안 | 같은 입력으로 재검증 | diff 검토와 채택 |
| 규칙 초안 | 표와 필드 형식 | 요구사항과 맞는지 승인 |

AI는 사용자가 연 Claude Code에서 움직이거나, 사용자가 "연결"에서 직접 연결한 서비스를 "연결한 AI에게 맡기기"를 누른 때에만 서버가 부른다. 연결하지 않으면 서버는 어떤 모델도 부르지 않는다. "시험 상황 자동으로 만들기"는 AI가 아니라 정해진 방법으로 입력을 만든다. 어느 쪽이든 실행과 판정은 실행기가 하고, 실행할지는 사람이 정한다.

## 알아 둘 한계

- 위반이 없다는 결과는 시험한 입력에서 문제가 없었다는 뜻이다. 안전을 보장하지 않는다.
- 빌드(Gradle, Maven)는 이 PC에서 바로 돈다. 믿는 저장소만 등록한다. AI 수정안은 `src/main`, `src/test` 파일만 바꿀 수 있지만 테스트 코드는 빌드할 때 실행되므로 채택 전에 diff를 읽어야 한다.
- 서버는 이 PC에서만 열리고 로그인이 없다. 같은 PC의 다른 프로그램은 결정 API를 부를 수 있다. 플러그인에는 결정 도구가 없지만 강제 장치는 아니다.
- 한 번에 한 건만 실행한다.

## 막혔을 때

오류가 나면 화면이 그 자리에서 원인 한 줄과 "해결 방법 보기"를 보여 준다. 누르면 그 오류의 안내 화면으로 가서 왜 생겼는지, 할 일, 바로 가기 버튼을 본다. 모든 오류의 안내는 "도움말" 화면(`#/help`)의 "오류가 났을 때 할 일"에 모여 있고(같은 화면에 개념 설명과 자주 묻는 것도 있다), 터미널 명령도 오류 아래에 같은 안내를 적는다. 처음 쓰는 순서는 `#/start`에 있다. 아래 표는 Claude Code와 연결 파일을 쓸 때 자주 만나는 것들을 따로 모은 것이다.

| 보이는 것 | 할 일 |
|---|---|
| Claude가 mergeguard 도구를 못 찾음 | 서버를 켜고 `/mcp`에서 다시 연결 |
| 프로젝트가 "사용할 수 없음" | `server/bin/mergeguard doctor <id>`로 등록된 경로 확인. 저장소를 만들거나 `register`를 다시 실행. 서버 재시작은 필요 없다 |
| `NO_APPROVED_RULES` | 4번에서 규칙을 승인 |
| `BRANCH_MOVED` | 분석 뒤 커밋이 생겼다. `/mergeguard:check`를 새로 |
| `BUILD_FAILED` | 실행 화면의 build.log 확인. 저장소에서 `./gradlew bootJar test`(Maven은 `mvn package`)가 되는지 본다. `mergeguard try`로 한 브랜치만 먼저 본다 |
| 연결 시험에서 400, 409 등으로 거절됨 | "앱의 답" 줄에 앱이 돌려준 본문의 앞부분이 나온다(비밀 값은 `***`로 가린다). 상품보다 주문을 먼저 보낸 것처럼 순서가 틀렸으면 `steps`의 순서를 바꾼다 |
| 연결 시험에서 404나 5xx | `steps`의 주소와 본문을 그 브랜치의 컨트롤러와 맞춘다. 그 브랜치에 없는 기능의 요청에는 `feature`를 적는다 |
| "기능 구분" 점검이 필요로 나옴 | `features[].whenFile`의 경로가 어느 브랜치에도 없거나, `whenText`의 글자가 어느 브랜치의 그 파일에도 없다. 오타인지 본다 |
| 합친 결과에서만 요청이 403 등으로 거절됨 | 합쳐서 생긴 문제일 수 있다. `accept`에 적으면 가려진다. 성공해야 하는 요청이면 `succeeds` 규칙을 승인하고 다시 점검한다. 정상적인 거절이면 결과 화면에서 이유를 적어 확인한다(4번) |
| `REFUSED_AFTER_MERGE` | 위와 같은 일로 판정을 미뤘다. 점검 환경의 문제가 아니다. 괄호 안에 거절된 요청과 응답이 있다. 괄호가 없으면 거절 때문에 끝까지 돌지 못한 것이라 정상으로 확인할 수 없다 |
| 일부 버전에만 있는 주소라 404가 남 | `accept`에 404는 적을 수 없다. 그 단계에 `feature`를 적고 `features`에서 그 기능이 있는 버전을 구분한다(새 파일이 없으면 `whenText`) |
| 연결 시험 중에 모르는 Docker 이미지가 받아짐 | 그 저장소의 팀 테스트가 받은 것이다(Testcontainers 등). 연결 파일에 `"runTests": false`를 적으면 테스트를 건너뛴다 |
| 요청이나 관측이 401, 403 | 로그인 단계의 `save`와 `headers`를 본다. 로그인 단계가 그 버전에서 건너뛰어지지 않았는지 확인 |
| 서비스 이미지가 없다는 메시지 | `docker pull <이미지>`를 직접 실행 |
| `ENVIRONMENT_ERROR`, `TIMEOUT` | app.log 확인. DB를 함께 띄웠다면 실행 화면의 service-<이름>.log도 본다. 기능 목록이 기대와 다르다는 메시지면 `features`를 본다. 외부 DB나 네트워크를 찾고 있지 않은지 본다 |
| `TEXT_CONFLICT` | Git 충돌이다. 먼저 충돌을 풀어야 시험할 수 있다 |
