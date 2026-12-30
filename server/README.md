# 실행 서버 (M2)

웹 화면이 부르는 HTTP API. 입력을 검사하고, 등록된 로컬 실험 저장소에 대해 `runner/`의 네 버전 실행기를 별도 프로세스로 부르고, 실행 상태와 기록을 파일로 보관한다. 판정 규칙과 실행 방법은 여기 없다(backend/, runner/ 그대로 사용). API 모양은 [API.md](API.md).

## 실행

```bash
# 0. (처음 한 번) 실험 저장소와 실행기 설치본
lab/build-notice-lab.sh ../MergeGuard-lab/notice-lab
(cd runner && ./gradlew installDist)

# 1. 서버 (server/ 폴더에서. 설정의 상대 경로가 server/ 기준)
cd server
./gradlew test          # 단위·API 테스트(가짜 실행기 사용, Docker 불필요)
./gradlew bootRun       # 또는: ./gradlew bootJar && java -jar build/libs/mergeguard-server.jar
                        # 켜져 있는 서버의 jar를 덮어쓰지 않으려면 ./gradlew bootJar -PlibsDir=libs-next

# 2. 실제 실행기로 끝까지 확인 (다른 터미널, 약 3분)
./verify-server.sh > evidence/<날짜>-server-e2e.log 2>&1
```

Docker가 없으면 `java -jar build/libs/mergeguard-server.jar --mergeguard.isolation=process`.

## 내 프로젝트와 Claude Code

`bin/mergeguard start|init|register|try|draft-rule|check|doctor|approve|reject|approve-rule|reject-rule`. 처음부터 쓰는 순서는 [docs/QUICKSTART.md](../docs/QUICKSTART.md), 플러그인은 `plugin/`.

- `start`는 실행기, 서버, 화면(`web/dist`, Node 20 이상)을 빌드해 켠다. 서버가 화면도 같은 주소에서 내보내므로 `http://127.0.0.1:8080` 하나만 열면 된다. 이미 빌드한 jar를 쓰려면 `MERGEGUARD_JAR=<경로>`.
- 화면 첫 화면에서 GitHub 저장소 주소를 넣으면 `data/repos/<id>`로 받아 등록한다(API.md "저장소 받기"). `register --example`은 예제로 표시한다.
- `init [저장소 폴더]`는 소스에서 JSON API 주소를 찾아 `mergeguard/adapter.json` 뼈대를 만든다(이미 있으면 그대로 둠, 본문과 입력은 사람이 채움).
- `draft-rule <id> <파일>`은 직접 쓴 규칙을 초안으로 넣는다(승인은 따로). `check <id> <A> <B> [--input 파일]... [--inputs 폴더] [--saved] [--fixed 고친 브랜치]`는 켜져 있는 서버에 점검을 맡기고 결과를 출력한다. 종료 코드: 문제 없음 0, 규칙 위반 1, Git 충돌 2, 판정 보류나 시작 실패 3. 입력이 둘 이상이면(또는 `--saved`) 묶음 점검으로 돌려 입력별 결과와 전체 결과를 내고, 종료 코드는 전체 결과를 따른다.
- `try <id> [브랜치]`는 한 브랜치만 빌드해 띄우고 예시 입력을 보내 연결 파일이 맞는지 본다.
- `register`는 인자 없이 저장소 폴더에서 실행하면 폴더 이름을 ID로 쓴다. `projects/<id>/`에 저장소 경로, 연결 파일 사본, 규칙을 둔다(Git 제외). 서버를 다시 켜지 않아도 보인다.
- 서버는 모델을 부르지 않는다. `/mcp`로 들어온 AI 제안을 검사하고 `data/analyses/<id>/analysis.json`에 저장한다.
- 승인 명령은 사람이 연 터미널에서만 된다(콘솔이 없으면 거절). 서버에 로그인은 없으므로 같은 PC의 다른 프로그램이 HTTP로 결정을 보내는 것까지 막지는 못한다.

## 설정 (src/main/resources/application.yml)

| 키 | 기본값 | 뜻 |
|---|---|---|
| `server.address` | 127.0.0.1 | 이 PC에서만 접속. 실행기를 부르는 서버라 외부에 열지 않는다 |
| `mergeguard.runner-command` | ../runner/build/install/mergeguard-run/bin/mergeguard-run | 실행기 설치본 |
| `mergeguard.isolation` | docker | docker 또는 process |
| `mergeguard.data-dir` | data | 실행 기록 폴더(Git 제외) |
| `mergeguard.projects-dir` | projects | `bin/mergeguard register`가 쓰는 폴더 |
| `mergeguard.web-dir` | ../web/dist | 빌드한 화면 폴더. index.html이 있으면 `/`에서 내보낸다 |
| `mergeguard.run-timeout` | 20m | 실행 한 건 제한. 넘기면 프로세스를 끝내고 failed |
| `mergeguard.schema` | ../examples/input.schema.json | 입력 스키마 |
| `mergeguard.projects` | notice-lab, booking-lab | 실행을 허용하는 저장소 목록(id, domain, title, repo, 선택 pair). 명령줄 인자로 `projects`를 주면 목록 전체가 바뀐다 |

예약 도메인 실험 저장소가 생기면 `projects`에 한 항목을 더한다(예: `id: booking-lab, domain: booking, repo: ../../MergeGuard-lab/booking-lab`). 실행기가 booking 입력을 받게 되면 서버 코드는 바꿀 필요가 없다.

## 저장 구조 (data/runs/&lt;runId&gt;/)

| 파일 | 내용 |
|---|---|
| job.json | 서버 상태: runId, parentRunId, kind, status, projectId, domain, caseId, source, inputSha256, 브랜치, 접수·시작·종료 시각, runnerRunId, error |
| input.json | 실행에 쓴 입력 바이트(해시 대상, 다운로드 원본) |
| runner.log | 실행기 출력 |
| runner/&lt;runnerRunId&gt;/ | 실행기 기록 그대로(run.json, 버전별 observation.json·로그) |
| replay-of | 재실행일 때 원본에서 복사해 온 실행기 폴더 이름 |

재실행은 원본의 run.json·input.json을 새 실행 폴더로 복사한 뒤 거기서 `mergeguard-run replay`를 돌린다. 원본 폴더에는 쓰지 않는다(테스트와 e2e 로그에서 원본 파일 해시가 같음을 확인).

## 지키는 것

- 요청은 프로젝트 ID와 브랜치 이름만 준다. 저장소 경로·URL·명령은 받지 않는다. 브랜치는 형식 검사(옵션처럼 보이는 `-x`, `..`, 공백 차단) 뒤 저장소에 실제로 있는 로컬 브랜치인지 확인한다.
- 실행기 호출은 셸을 거치지 않는 인자 목록이다.
- 입력은 스키마 → 판정 모듈 파서 순으로 검사하고, 통과한 것만 실행기에 넘긴다.
- 한 번에 한 건만 실행한다. 서버를 끄면 돌던 실행을 멈추고 치운 뒤 `failed / SERVER_STOPPED`로 남긴다. 갑자기 꺼졌으면 다음 시작 때 `failed / SERVER_RESTARTED`로 남기고 그 실행이 띄운 것만 치운다(결과를 지어내지 않음).
