# Claude Code 플러그인 마켓플레이스 준비 (2026-12-22, PLUGIN-01)

## STATUS.md에 추가

### 2026-12-22 (플러그인 마켓플레이스, PLUGIN-01) / Claude Code(Opus 5.5, 조율 담당 전달: 배포 계획 4단계) / 기준: PR 60의 `docs/docs-english-readme-ai`(main `a5fc8cf` 위)

- 변경 파일 — `plugin/mergeguard/.claude-plugin/plugin.json`(homepage, repository, icon, privacyPolicyUrl, keywords), `plugin/mergeguard/.claude-plugin/icon.png`(조직 프로필 그림, 512px), `plugin/mergeguard/README.md`, `plugin/mergeguard/skills/check/SKILL.md`, `plugin/mergeguard/skills/rules/SKILL.md`, `docs/PRIVACY.md`(새 초안), `README.md`, `README.ko.md`, `docs/QUICKSTART.md`.
- 바꾼 것 — 저장소 맨 위 `.claude-plugin/marketplace.json`은 이미 있었고 고치지 않았다. 플러그인 README의 한 줄 설치 `/plugin install mergeguard --marketplace ...`는 Claude Code에 없는 옵션이라 두 줄 설치로 고쳤다. check, rules 명령이 소스 폴더 경로(`server/bin/mergeguard`)만 적고 있어서 설치본의 `mergeguard`를 먼저 적었다. `claude plugin validate`의 디렉터리 점검 경고 셋(아이콘 없음, 개인정보 주소 없음, README의 `http://127.0.0.1:8080`을 문서 주소로 잡음)을 없앴다.
- 실행 명령과 결과 — 맥의 Claude Code 2.1.353(데스크톱 앱에 든 CLI). `claude plugin validate .`과 `plugin/mergeguard`, `plugin` 모두 통과, 경고 없음. 다른 설정에 손대지 않으려고 `CLAUDE_CONFIG_DIR`를 임시 폴더로 두고 `claude plugin marketplace add mergeguard-dev/MergeGuard`(main) 다음 `claude plugin install mergeguard@mergeguard`를 실제로 했다. 비공개 저장소지만 이 PC의 git 로그인으로 받아졌다. 명령 3개(check, rules, setup)와 MCP 서버 1개가 잡혔고 `claude mcp list`에서 `plugin:mergeguard:mergeguard`가 8080 서버에 Connected였다. `MERGEGUARD_URL`을 바꾸면 그 주소로 붙는 것도 봤다(없는 포트로 주면 연결 거부). 이 브랜치(`#feature/plugin-marketplace`)로도 같은 설치를 해 고친 명령 글이 들어간 것을 봤다. 임시 설정 폴더는 지웠다.
- 설치본과 맞는지 — 명령들이 부르는 MCP 도구 이름(list_projects, draft_rules, start_run, get_run, propose_adapter, propose_fix 등 14개)을 v0.10.0 태그의 `McpController.java`에 모두 있는 것으로 대조했다. 도구 이름 앞 `mcp__plugin_mergeguard_mergeguard__`는 플러그인 이름과 서버 이름에서 나오는 것과 같다.
- 확인하지 못한 것 — 8080은 v0.10.0 설치본이 아니라 소스 폴더에서 켠 개발판(version dev)이다. 디스크가 3GB라 v0.10.0을 다시 설치해 켜지 않았다. Claude Code 대화에서 `/mergeguard:check`를 실제로 불러 보지는 않았다(로그인한 대화가 필요하다). 플러그인 판은 0.1.0 그대로 두었다(제품 판과 따로 둔다는 앞선 결정).
- 사람이 확인할 판단 — `docs/PRIVACY.md` 초안의 내용, 플러그인 아이콘으로 조직 프로필 그림을 쓴 것. 공개 디렉터리 제출은 하지 않았다.
- 다음 세션의 첫 작업 하나 — 디스크가 넉넉해지면 v0.10.0 설치본을 켜고 Claude Code 대화에서 `/mergeguard:check`로 예제를 점검해 본다.

## AI_LOG.md에 추가

## 2026-12-22 PLUGIN-01 Claude Code 플러그인 마켓플레이스 준비 김수빈(요청)

- 해결하려던 문제 — 공개 뒤 `/plugin marketplace add mergeguard-dev/MergeGuard` 한 번으로 설치되게. 플러그인 README의 한 줄 설치가 없는 옵션이었고, 명령들이 소스 폴더 경로만 적었고, 디렉터리 점검 경고가 셋 있었다.
- 도구 — Claude Code(Opus 5.5), Claude Code CLI 2.1.353.
- 주요 프롬프트 — 조율 담당 전달: 저장소의 marketplace.json으로 설치되게 하고, plugin.json·명령·MCP 설정이 v0.10.0 설치본과 맞는지 확인하고, README(영·한)에 설치 줄을 넣는다. 맥에서 실제 설치까지 해 본다. 새 저장소 생성과 공개 전환은 하지 않는다.
- AI가 쓴 것 — 위 변경 전부, `docs/PRIVACY.md` 초안.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈). 개인정보 문서는 특히 사람이 읽어야 한다.
- 오류와 해결 — 없음. 공개 점검(`tools/check_public.sh`)은 main에서 이미 실패한다(PR 52가 넣은 AiClientAnthropicTest.java의 시험용 가짜 키). 이 작업과 무관해 고치지 않았다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
