# 연결 시험의 실패 문구에 다음 할 일, 여러 모듈 저장소의 jar 찾기 (2026-12-22)

## 바꾼 것 (runner)
- `BuildHints`(새 파일): 빌드 로그에서 Java 판 불일치, 컴파일 오류, 팀 테스트 실패, 의존성 받기 실패, mvn 없음, 메모리 부족을, 앱 로그에서 DB 연결 실패, Java 판, 포트 충돌, 실행용이 아닌 jar, 없는 설정(빈·플레이스홀더)을 알아보고 할 일을 한 줄씩 준다.
- `Smoke`(연결 시험): 빌드가 실패하면 "실행할 jar를 정하지 못했다" 대신 "빌드가 실패했습니다(종료 코드 N)"와 할 일을 보여 준다. 빌드는 됐는데 jar를 못 정하면 찾은 jar 목록과 artifact에 적을 예를 보여 준다. 앱이 켜지지 못하면 앱 로그에서 찾은 할 일을 붙인다.
- `FourVersionRunner`: 빌드가 실패해 jar가 없으면 설명을 "빌드 실패(종료 코드 N). 할 일: …, build.log 참고"로 적는다. 상태(BUILD_FAILED)는 같다.
- `CustomDomain.artifact`: 맨 위의 build/libs, target에 jar가 없으면 두 단계 아래 모듈 폴더에서 찾는다. 하나면 그것, 여럿이면 Spring Boot로 묶인 jar(BOOT-INF)가 하나뿐일 때 그것. 맨 위에 jar가 있으면 전과 같다. 또 맨 위 build/libs가 있어도 실행 jar가 없으면 target을 본다(전에는 거기서 멈췄다).

## 판정과 20건 평가에 주는 영향
- 판정 규칙은 바꾸지 않았다. 20건 평가 저장소는 맨 위에 jar가 있어 고르는 jar가 같다.
- 바뀌는 것: 전에는 jar를 못 찾아 BUILD_FAILED였던 여러 모듈 저장소가 이제는 빌드되고 실행된다. 기록의 설명 문장(detail)이 빌드 실패 때 달라진다.

## 확인한 것
- 맥 디스크가 모자라 이 맥에서는 빌드하지 않았다. GitHub Actions의 ci로 확인한다.
- 새 테스트 5개(CustomDomainTest): 모듈 폴더의 jar 하나, 여럿이면 Spring Boot jar, 맨 위가 먼저, 빌드 로그의 할 일, 앱 로그의 DB 할 일.
