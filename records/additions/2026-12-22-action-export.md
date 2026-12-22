# GitHub Action 쓰기 쉽게: CI용 파일 내보내기, 고정 태그, 영어 설명 (2026-12-22, ACTION-03)

기능 PR이 STATUS.md와 records/AI_LOG.md를 직접 고치면 다른 PR과 충돌해서 여기에 따로 적는다.

## STATUS.md에 추가

### 2026-12-22 (GitHub Action 쓰기 쉽게, ACTION-03) / Claude Code(Fable 5.2, 김수빈의 말 "보완해야 할 것, 사용자가 쓰기 어려워 보이는 부분들 그런 것들 다 찾아서 스레드 각각 파서 다 진행해", 사용성 점검 묶음 10) / 기준: main `05fa1c2`

- 변경 파일 — 서버 `CiExport.java`, `CiExportController.java`(새 파일), `Cli.java`(명령 이름 하나와 넘기는 한 줄), `guides.json`(`EXPORT_NOT_READY`), `server/API.md`, 테스트 `CiExportTest.java`. 실행 스크립트 `packaging/mergeguard`, `packaging/mergeguard.ps1`, `server/bin/mergeguard`(export를 넘기고 사용법 한 줄). 화면 `web/src/components/CiExport.tsx`(새 파일), `ProjectScreen.tsx`(두 줄), `api/client.ts` `http.ts` `types.ts`, `index.css`, 테스트 `ciexport.test.tsx`. Action `action.yml`(설명, 단계 이름, 오류 안내를 영어로. `language` 기본값 `en`), `.github/workflows/action-selftest.yml`(`language: ko`), `.github/workflows/release.yml`(큰 판 태그 옮기기, 판 태그에서만 돌게). 문서 `docs/GITHUB-ACTION.md`, `docs/QUICKSTART.md`, `README.md`, `README.ko.md`.
- 한 일 (10-1) — `mergeguard export <id> [저장소 폴더] [--workflow] [--force]`와 `GET /api/projects/{id}/export`, 프로젝트 화면의 "CI용 파일 받기". 승인한 규칙만 `{requirement, rule}` 배열로 내보낸다. 연결 파일이 뼈대나 승인 전 AI 초안이거나 승인한 규칙이 없으면 내보내지 않고 이유를 말한다. 화면에서 GitHub 주소로 받아 온 저장소 폴더에는 쓰지 않는다(받아 온 저장소를 바꾸지 않는다는 규칙). 저장소의 파일과 내용이 다르면 아무것도 쓰지 않고 `--force`를 요구한다. 커밋과 푸시는 하지 않는다.
- 한 일 (10-3) — 문서와 README의 예시를 `@main`에서 `@v0.11.0`으로 바꾸고 "어느 판으로 부를까" 표를 넣었다. 릴리스 워크플로가 판 태그를 올릴 때 `v0` 태그를 그 판으로 옮기게 했다.
- 실행 명령과 결과 — 클라우드 Linux 컨테이너(JDK 21)에서 `cd server && ./gradlew test`: 197건 중 실패 0, 건너뜀 2. `cd web && npx vitest run`: 120건 통과, `npx tsc -b` 통과. `packaging/action/summary-test.sh` 통과, `tools/check_public.sh` 통과. 예제 저장소 stockroom으로 끝까지 돌려 봄: 등록 → 규칙 초안 → 승인 전 `export`는 거절(이유와 안내 출력) → 서버를 켜고 승인용 값으로 승인 → `GET …/export`가 파일 셋을 돌려줌 → `mergeguard export stockroom --workflow`가 세 파일을 씀 → 쓴 `rules.json`이 `lab/stockroom-src/mergeguard/rules.json`과 같은 내용, `adapter.json`은 글자 그대로 같음 → 다시 실행하면 "같음".
- 처음 실패한 것 — 서버 전체 테스트에서 `GuidesTest`가 새 오류 코드 `EXPORT_NOT_READY`의 안내가 없다고 실패해 `guides.json`에 더했다. 내보낸 연결 파일 끝에 줄바꿈을 붙였더니 저장소에 이미 있는 같은 파일과 "다름"으로 나와, 글자 그대로 내보내게 고쳤다.
- 남은 문제와 미실행 검증 — 이 작업 환경에는 저장소에 올릴 권한이 없어 **GitHub Actions에서는 돌려 보지 못했다.** 그래서 영어로 바꾼 `action.yml`의 자체 시험(`action-selftest`), 릴리스 워크플로의 `v0` 태그 옮기기(릴리스를 내야 돈다), 윈도우 실행 스크립트의 `export`는 확인하지 못했다. 10-2(다른 저장소에서 `uses:`로 부르기, 포크 PR)는 시험용 공개 저장소가 필요해 하지 않았다.
- 사람이 확인할 판단 — `language` 기본값을 `en`으로 바꾼 것(한국어 요약을 원하면 `language: ko`. `mergeguard export --workflow`가 만드는 예시에는 `language: ko`가 들어 있다). `@v0` 태그를 둘지. 시험용 공개 저장소를 만들지.
- 다음 세션의 첫 작업 — 이 브랜치를 올려 CI(`ci`, `action-selftest`, `release`의 묶음 검사)가 통과하는지 본다.
