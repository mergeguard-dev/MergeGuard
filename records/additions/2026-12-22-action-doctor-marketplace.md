# 2026-12-22 Action: 등록 뒤 "승인된 규칙이 없습니다" 줄 빼기, Marketplace 준비

- Action은 `mergeguard register` 바로 뒤에 저장소의 규칙 파일을 승인으로 적용한다. 그런데 register가 보여 주는 점검 항목에 "필요 rules: 승인된 규칙이 없습니다"가 나와 CI 로그가 문제처럼 보였다. 그 줄만 빼고, register가 실패하면 출력을 모두 보인다.
- Marketplace 목록 조건 점검: 공개 저장소, 맨 위 action.yml 하나, 이름, branding은 갖춰져 있었다. 설명이 141자라 125자 안(117자)으로 줄였다. 이름 주소(marketplace/actions/mergeguard-check)는 비어 있다.
- docs/GITHUB-ACTION(한국어, 영어)에 Marketplace 절을 더했다. 올리는 것(약관 동의, 2단계 인증, 릴리스에서 Publish 선택)은 사람이 하고, 아직 하지 않았다.
