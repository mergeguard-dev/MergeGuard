# UX-COPY-02 오류 안내의 포트를 실제 포트로 채우기

## AI_LOG.md에 추가

### 2026-12-22 UX-COPY-02 안내 글의 8080 고정을 켜려던 포트·화면이 열린 포트로 바꿈 김수빈(요청)

- 해결하려던 문제와 기존 동작 — START_PORT_IN_USE, FORBIDDEN_HOST, SERVER_REQUIRED 안내가 8080을 그대로 적었다. 다른 포트로 켠 사람에게는 틀린 주소와 틀린 `lsof`/`netstat` 명령이 나왔다. 8081로 켜다 막힌 사람에게도 "--server.port=8081로 켜라"고 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — guides.json의 해당 문장에 `{port}`와 `{otherPort}` 자리를 두었다. 서버는 `Guides.fill`로 채운다. 켤 때 포트가 막히면 `ServerApplication.requestedPort`가 Spring과 같은 순서(명령줄 `--server.port`, 시스템 속성, `SERVER_PORT`, 기본 8080)로 켜려던 포트를 찾는다. 터미널 명령의 안내는 `MERGEGUARD_URL`의 포트를 쓴다. 화면은 `fillPort`로 주소창의 포트를 쓰고, 포트가 없는 주소(정적 사본)에서는 8080을 쓴다. FORBIDDEN_ORIGIN은 이미 "기본 8080"이라 적고 있어 두었다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `server/gradlew test --no-daemon --tests mergeguard.server.GuidesTest` 9건 통과(새 테스트 1건: 8090이면 8090과 8091로 채움, 기본 8080, 포트 읽기 순서). 처음에는 새 코드의 "SERVER_PORT" 글자를 오류 코드로 잡아 실패해서 GuidesTest.NOT_ERRORS에 넣었다. `web`: `tsc -b` 종료 0, `vitest run` 108건 통과(새 테스트 1건: 채우기와 화면의 모든 안내에 채우지 않은 자리가 남지 않음), `oxlint` 통과. 서버 전체 테스트와 실제로 포트를 막아 켜 본 것은 하지 않았다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (문구 2: 안내의 포트) / Claude Code(문구 점검 후속)

- 변경 파일 — `server/src/main/resources/guides.json`, `Guides.java`, `ServerApplication.java`, `GuidesTest.java`, `web/src/guides/guides.ts`, `web/src/screens/guides.test.tsx`.
- 한 것 — 안내 글의 포트를 실제 포트로 채운다.
- 남은 것 — 실제로 포트를 막아 켜 보기.
