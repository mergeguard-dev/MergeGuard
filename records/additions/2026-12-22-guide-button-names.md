# UX-COPY-01 오류 안내와 문서가 화면에 없는 버튼 이름을 가리키던 것 바로잡기

## AI_LOG.md에 추가

### 2026-12-22 UX-COPY-01 오류 안내·첫 실행 안내·문서의 버튼 이름을 화면과 맞춤 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 오류 안내(guides.json)와 첫 실행 안내, 문서가 화면에 없는 버튼을 누르라고 했다. "AI 없이 만들기"(4곳과 첫 실행 안내)는 어느 화면에도 없다. AI 없이 시험 입력을 만드는 버튼은 새 점검 화면의 "시험 상황 자동으로 만들기"이고, AI 분석이 실패했을 때는 분석 화면의 "AI 없이 이어 가기"다. "연결 끊기"(AI_SETTINGS_BROKEN)와 "연결 해제"(README.ko.md, packaging/INSTALL.md)는 실제로 "AI 없이 쓰기" 버튼이다. "이 PC의 무료 모델"(AI_NOT_CONNECTED)은 연결 화면에서 "무료 모델 쓰기"라는 제목이다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 안내 6문장, 첫 실행 안내 1곳, 문서 2곳의 버튼 이름만 화면의 글자(web/src/screens의 SettingsScreen, RunSetup, AnalysisScreen)와 같게 바꿨다. 동작은 바꾸지 않았다. "시험 상황 자동으로 만들기"가 AI에 보내지 않는다는 것은 그 버튼이 `engine: 'builtin'`으로 분석을 만드는 것을 보고 적었다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥 디스크 여유가 3GB 남짓이라 빌드와 테스트는 돌리지 않았다. guides.json이 JSON으로 읽히는지 python으로 확인했고, 바꾼 글자를 단언하는 테스트가 없는 것을 grep으로 확인했다(GuidesTest는 코드 목록과 빈 문장만 본다). 화면에서 눈으로 본 것은 아니다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (문구 1: 안내의 버튼 이름) / Claude Code(새 사용자 입장 문구 점검)

- 변경 파일 — `server/src/main/resources/guides.json`, `web/src/screens/GuideScreens.tsx`, `README.ko.md`, `packaging/INSTALL.md`.
- 한 것 — 안내가 가리키는 버튼 이름을 화면과 맞췄다.
- 남은 것 — 디스크가 돌아오면 web 테스트와 GuidesTest 한 번.
