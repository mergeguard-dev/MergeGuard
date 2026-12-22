# 2026-12-22 AI 연결 단계별 안내서

- docs/AI-SETUP.md, docs/AI-SETUP.ko.md를 더했다. 무료 모델, Claude Code, 내 API 키(Claude, OpenAI), AI 없이, GitHub Action의 다섯 길을 처음부터 끝까지 적고, 연결 확인, 자주 보는 오류, 연결 끊기와 키 지우기를 붙였다.
- README 두 개의 "AI는 어디까지 하나"에서 안내서로 잇고, 연결 화면에 "단계별 안내" 링크와 키 연결의 짧은 순서를 넣었다.
- GitHub Action은 AI를 부르지 않으므로 사용자 저장소에 AI 키가 필요 없다고 적었다. 저장소의 AI_API_KEY는 MergeGuard 개발용 야간 검사에만 쓰인다.
- 비용 표는 측정이 아니라 상한 계산(호출 4번, 답 16000 토큰)이다. 가격 출처: claude-api 참고(2026-11), OpenAI gpt-5-nano 모델 페이지(2026-12-22 확인).
- 키 만들기와 한도 화면의 메뉴 이름은 Claude 지원 문서와 각 Console을 보고 적었고, 바뀔 수 있다고 적어 두었다.
