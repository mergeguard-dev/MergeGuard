# USE-34 규칙 되돌리기와 연결 파일 양식 (사용성 점검 묶음 3, 4)

## AI_LOG.md에 추가

### 2026-12-22 USE-34 규칙 승인 취소·고치기·지우기, 연결 파일 양식 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 사용성 점검(2026-12-22)의 묶음 3과 4. (4-1) 한 번 승인하거나 거절한 규칙은 화면에 단추가 없고 API는 `ALREADY_DECIDED`로 거절해, 오타 난 규칙을 승인하면 `rules.json`을 손으로 고쳐야 했다. (3-1) AI가 없으면 연결 파일을 빈 JSON 글상자에 손으로 써야 했다. (3-2) 뼈대가 체크아웃된 브랜치만 읽어 두 브랜치가 더한 주소가 빠졌다. (3-4) 연결 시험이 통과해도 관측한 행이 접힌 로그 안에 있었다. (4-2) 규칙 양식의 필드 이름을 검사하지 않았다. (3-6) 준비 전에도 "병합 전 점검" 단추가 눌렸다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 클라우드 리눅스 컨테이너.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 서버: 규칙 결정에 `pending`(결정 취소), `DELETE /api/projects/{id}/rules/{ruleId}`, `POST …/rules`의 `replace`(화면에서만), 규칙 항목의 `history`, 지운 규칙을 남기는 `rules-removed.json`. `GET /api/projects/{id}/adapter/scan`(모든 브랜치의 주소, 요청 본문 필드, 기능 구분 제안. `AdapterScan`, `AdapterScaffold.parse/fields`). 연결 시험 상태의 `observed`와 JVM 알림 줄 빼기. 화면: `ProjectScreen.tsx`를 `ProjectAdapter.tsx`, `ProjectRules.tsx`로 나눔. 규칙 목록의 "승인 취소", "고치기", "지우기"와 지난 기록. 연결 파일 양식(`AdapterForm.tsx`, 계산은 `model/adapterForm.ts`)과 접어 둔 JSON 글상자. 관측한 행 표, 규칙 양식의 필드 목록과 없는 필드 알림, 준비 전 점검 단추 끄기.
- 제안과 다르게 한 것 — 없는 필드를 적은 규칙을 서버가 거절하게 하지는 않았다. 연결 시험은 한 브랜치만 보므로 다른 브랜치가 더한 필드를 오타로 잘못 막을 수 있다. 화면에서 알리기만 한다. 터미널 명령(규칙 취소·지우기)과 `runner/`는 다른 묶음의 파일이라 손대지 않았고, 관측한 행은 실행기가 쓴 글을 서버가 읽어 낸다(실행기는 표마다 앞의 3행만 쓴다).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `server/gradlew test` 193건 통과, 2건 건너뜀(바꾸기 전 191건 가운데 190건 통과와 같은 묶음에 새 테스트 3건). `web`: `tsc -b` 종료 0, `vitest run` 141건 통과(바꾸기 전 117건), `npm run build` 정상. `tools/check_public.sh` 통과. 같은 날 사용성 PR 여섯 개(도움말, 문서, 불러오기, AI 연결, 결과 화면, Action 내보내기)를 쌓은 것 위로 옮긴 뒤 다시 돌려 서버 211건, 화면 162건 통과. 실제 화면: `lab/build-stockroom-lab.sh`로 만든 재고 예제를 등록하고 headless Chrome으로 양식만 눌러 연결 파일을 만들어 저장(서버 검사 통과), `feature/cancel-order` 연결 시험 통과(약한 격리), 없는 필드 `stok` 알림, 규칙 승인 뒤 고치기와 다시 승인까지 확인. 확인하지 못한 것: Docker 격리에서의 연결 시험, `web/scripts/e2e-screen.mjs`의 전체 실행(3단계의 글상자 여는 순서만 고쳤다), Windows와 macOS, 코틀린 저장소에서의 본문 필드 읽기(단위 테스트만).
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (사용성 묶음 3, 4: 규칙 되돌리기와 연결 파일 양식) / Claude Code

- 변경 파일 — `server`: `CustomProjects.java`, `AnalysisController.java`, `AdapterScaffold.java`, `AdapterScan.java`(새 파일), `AutoSetup.java`, `guides.json`, `AiFlowTest.java`, `AdapterScanTest.java`(새 파일), `API.md`. `web`: `ProjectScreen.tsx`, `ProjectAdapter.tsx`, `ProjectRules.tsx`, `AdapterForm.tsx`, `model/adapterForm.ts`, `api/*`, `index.css`, 테스트 3개, `scripts/e2e-screen.mjs`. 문서: `README.md`, `README.ko.md`, `docs/QUICKSTART.md`, `docs/AI-SETUP*.md`.
- 남은 것 — 점검 묶음 3의 3-3(프로젝트 지우기), 3-5(등록 상태와 점검 준비 합치기), 묶음 4의 4-3(승인 전 규칙 미리 보기). 터미널의 규칙 취소·지우기 명령.
- 다음 세션의 첫 작업 — Docker가 켜진 PC에서 `web/scripts/e2e-screen.mjs`를 끝까지 돌려 양식이 들어간 화면으로도 통과하는지 본다.
