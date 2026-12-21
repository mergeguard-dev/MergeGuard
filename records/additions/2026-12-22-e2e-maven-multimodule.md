# CI의 끝까지 점검에 Maven 여러 모듈 저장소를 더함 (2026-12-22)

- `lab/build-stockroom-maven-lab.sh`(새 파일): stockroom 예제와 같은 코드·브랜치·커밋 순서를 Maven 여러 모듈 꼴로 만든다. 맨 위 pom.xml이 common(작은 라이브러리)과 app(Spring Boot 앱)을 묶고, Maven Wrapper는 두지 않는다.
- `lab/stockroom-maven/`: pom 세 개, common 모듈의 클래스 하나, 기능 표시 경로만 app/ 아래로 바꾼 연결 파일.
- `noai-e2e.yml`: 행렬에 stockroom-maven을 더했다. 이 러너의 mvn으로 빌드하고, jar 둘 가운데 Spring Boot 실행 jar를 골라 저장소 받기부터 점검까지 화면이 부르는 API 그대로 돌린다. 판정은 stockroom과 같은 VIOLATION이어야 통과다.
- 실행 jar를 모듈 폴더에서 고르는 일은 PR 32(feat(runner))에 있다. 이 PR은 그 위에 올렸다.
- 판정에 주는 영향: 없다. 시험만 더했다.
- 맥에서는 돌리지 않았다(디스크 부족). GitHub Actions에서 확인한다.
