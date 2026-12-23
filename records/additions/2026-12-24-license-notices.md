# 라이선스 고지에서 빠진 것 넣기

- 문제: (1) 화면만 올리는 데모 사이트에는 React, React DOM, Scheduler의 MIT 고지가 없었다. (2) 0.13.0 설치 묶음의 `THIRD_PARTY_NOTICES`에 jackson-core 안의 라이선스 파일 3개(FastDoubleParser 2개, Schubfach 1개)가 빠졌다. 이름이 LICENSE로 시작하는 파일만 모았기 때문이다. (3) EPL 2.0으로 배포되는 logback의 소스를 받는 곳이 없었다.
- 바꾼 것: web의 `npm run build`가 `dist/THIRD_PARTY_NOTICES.txt`를 만든다. `ThirdPartyNotices.java`는 이름에 LICENSE나 NOTICE가 든 파일을 모두 모으고, EPL 계열 라이브러리의 소스 주소를 적는다. 주소를 모르면 묶음을 만들지 않는다.
- 확인: 공개된 0.13.0 묶음의 jar로 고지를 다시 만들어, 모든 jar 안의 라이선스와 고지 파일이 들어간 것을 스크립트로 대조했다(빠진 것 3개에서 0개). 적은 소스 주소의 태그가 있는 것을 확인했다(logback v_1.6.8, common-annotations-api 3.0.0). web 테스트 197건 통과, 데모 방식으로 빌드해 고지 파일이 생기는 것을 확인했다.
- 확인하지 못한 것: 묶음 전체 빌드. 작업한 환경에서 Maven Central의 일부 파일을 받지 못했다. PR의 `release` 작업이 묶음을 만들어 확인한다.
- 이미 올린 0.13.0 묶음은 그대로다. 다음 판부터 새 고지가 들어간다. 데모 사이트는 main에 합치면 다시 배포된다.
