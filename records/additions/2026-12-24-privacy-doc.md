# 개인정보 안내에 빠진 내용 넣기와 영어판

- 바꾼 것: `docs/PRIVACY.md`에 GitHub 로그인이 받는 권한(`repo`, 읽기와 쓰기)과 로그아웃해도 GitHub의 허락이 남는다는 점, 외부 AI로 가는 것(시험할 상황은 변경 내용 최대 30만 자, 준비는 소스 최대 약 15만 자와 최대 4번 호출), 비밀 값이 일부만 가려진다는 점, 데모 사이트의 접속 기록을 더했다. 영어판 `docs/PRIVACY.en.md`를 새로 만들고 설치 묶음, README, AI-SETUP에서 가리키게 했다.
- 근거: `GitHubLogin.java`(scope, logout, `/user`), `AiAssist.java`(`MAX_DIFF_CHARS`, 보내는 항목), `SetupSource.java`(`MAX_TOTAL`, 설정 파일의 비밀 값 가리기), `AutoSetup.java`(`MAX_CALLS`), `ConnectController.java`(연결 시험), `RepoImporter.java`를 읽고 적었다.
- 코드의 동작은 바꾸지 않았다. 문서와 `packaging/build-dist.sh`의 복사 목록만 바뀐다.
- 남은 것: 문서 맨 위의 "초안, 검토 전" 표시는 김수빈이 읽고 확인한 뒤에 뗀다.
