# 슬래시 명령 실행 확인과 윈도우의 Docker 격리 검사

0.15.0 기록의 "확인하지 못한 것" 가운데 둘을 다룬다. 플러그인 슬래시 명령의 실행, 그리고 윈도우에서 권한을 줄인 컨테이너로 점검을 돌려 본 것.

## 슬래시 명령 셋을 실제 Claude Code로 실행 (확인함)

- 방법: Claude Code 2.1.358을 로그인 없이 쓰고, 모델을 부르는 주소(`ANTHROPIC_BASE_URL`)를 같은 PC의 가짜 모델 서버로 돌렸다. 가짜 서버는 사람이 미리 적은 대본대로만 답한다(`tools/e2e/plugin-commands/`). 유료 AI 호출은 0건이다. 키 자리에는 가짜 값을 넣었으므로 실제 서비스로 갔다면 거절됐을 요청이다.
- 진짜인 부분: Claude Code가 플러그인을 읽어 `/mergeguard:<명령>`을 SKILL.md 글로 펼치는 것, 플러그인의 MCP 서버(`/mcp`)에 붙어 도구 14개를 모델에게 보이는 것, 도구 호출과 그 허락, 서버가 호출을 확인해 받아들이거나 거절하는 것, 예제 저장소 네 버전을 Docker로 빌드해 띄운 실제 점검.
- 결과(공개된 0.15.0 설치 묶음, 클라우드 리눅스, Docker 격리, 2026-12-30). 한 번에 도는 스크립트 `tools/e2e/plugin-commands/run.sh`로 새 서버에서 처음부터 통과했다.
  - `/mergeguard:setup stockroom feature/cancel-order feature/deferred-stock`: list_projects, propose_adapter, draft_rules. 연결 파일은 AI 초안(ai-draft), 추정한 규칙 후보 1건은 승인 전으로 남았다. 승인 전에는 점검 요청이 409 ADAPTER_NOT_READY로 거절됐고, 화면 밖에서 보낸 승인은 403 APPROVAL_NOT_FROM_PERSON으로 거절됐다.
  - `/mergeguard:rules stockroom <요구사항 문장>`: list_projects, draft_rules. 규칙은 승인 전(pending)으로 남고 검사 방법이 한국어 문장으로 돌아왔다.
  - `/mergeguard:check feature/cancel-order feature/deferred-stock`: list_projects, start_analysis, read_file 2회, submit_analysis(코드 인용을 서버가 줄 번호까지 확인), propose_inputs(입력 2건 통과), start_run, get_run, get_observation 4회, explain_result, propose_fix. 실제 점검의 판정은 VIOLATION(STOCK_NOT_ABOVE_INITIAL), 관측한 재고는 BASE 4, A 10, B 10, MERGED 16이다. 제안 4건(입력 2, 원인 설명, 수정안)은 모두 사람이 정하기 전 상태로 남았다.
- 사람이 하는 승인(연결 파일, 규칙 1건)은 스크립트가 화면의 승인 API로 대신 눌렀고, 누가 눌렀는지에 스크립트 이름을 적었다. 사람이 읽고 승인한 것이 아니다.
- 찾아서 고친 것: `/mergeguard:setup`만 SKILL.md에 `allowed-tools`가 없어서, 묻고 답할 사람이 없는 실행(`claude -p`)에서 propose_adapter 호출이 거절됐다. 다른 두 명령처럼 이 명령이 쓰는 도구 셋을 적었다. 고친 뒤에는 따로 허락을 주지 않아도 끝까지 간다.
- 이 확인에 들어 있지 않은 것: 진짜 모델이 SKILL.md를 읽고 이 순서대로 하는지, 진짜 모델이 낸 분석, 입력, 설명, 수정안의 질. 대본은 판단하지 않는다. 유료 API 키로 실제 모델을 부르는 것도 하지 않았다(비용). 키 없이 확인되는 범위는 아래와 같다.

## 유료 AI 키 없이 확인되는 범위

- 확인됨(유료 호출 0건): 플러그인 설치와 명령 인식(plugin-install), 슬래시 명령의 펼침과 도구 호출과 실제 판정(위), 앱에 연결한 AI의 요청과 응답 처리(server 테스트의 가짜 AI 서버), 이 PC의 무료 모델로 한 연결 파일과 규칙 초안, 원인 묻기(auto-setup-live, screen-e2e-ai, local-model. 진짜 Ollama와 작은 모델).
- 확인 안 됨: 유료 서비스의 키를 실제로 넣고 부른 것, 그 모델이 낸 내용의 질, 요금과 한도에 걸렸을 때의 실제 응답.
- 유료 키로 화면 끝까지 가는 검사는 이미 있다(screen-e2e-claude, 2026-12-22 기록). 저장소 시크릿 `AI_API_KEY`가 있을 때만 밤마다 한 번과 직접 실행할 때 돌고, 한 번의 어림 상한은 가장 싼 모델로 약 $0.04다. 이번 작업에서는 이 검사를 돌리지 않았고, 시크릿이 있는지와 지난 실행 결과도 클라우드에서는 볼 수 없었다. 돌릴지는 돈이 드는 일이라 사람이 정한다.

## 윈도우에서 Docker 격리로 점검 (검사를 만들었고, 아직 한 번도 돌지 않음)

- `.github/workflows/windows-docker.yml`을 더했다. GitHub의 윈도우 러너에 Rancher Desktop(Apache-2.0, 엔진은 moby, WSL 2)을 깔아 리눅스 컨테이너를 켜고, 기본 격리(docker)로 서버를 켠 뒤 `tools/e2e-noai.sh`로 저장소 받기부터 점검까지 간다. VIOLATION이어야 통과다. 점검 중에 뜬 컨테이너가 root가 아닌 계정, 권한 모두 빼기, no-new-privileges로 떴는지 `tools/e2e/watch-containers.sh`가 적고 확인한다.
- 이 검사는 클라우드에서 돌릴 수 없어서 아직 결과가 없다. PR에서 처음 돈다. 처음 실행의 결과를 이 기록에 덧붙인다. 그때까지 윈도우의 Docker 격리는 "확인하지 못한 것"이다.
- `watch-containers.sh`는 리눅스에서 0.15.0으로 확인했다. 연결 시험 1개와 네 버전 4개가 모두 `user=65534:65534 capdrop=[ALL] secopt=[no-new-privileges] readonly=true`였다.
- 알아 둘 것: Docker Desktop은 쓰지 않았다. 설치할 때 Docker 구독 약관에 동의해야 해서다. Rancher Desktop 1.25.0은 Apache-2.0이고 따로 동의할 약관이 없다. 설치 파일(msi)은 받아서 sha256이 winget 목록의 값과 같은 것을 확인하고 그 값으로 고정했다. 러너의 WSL 2가 켜지다 멈추는 일이 알려져 있어 필수 검사로 두지 않는다.

- 검토 대기(김수빈).
