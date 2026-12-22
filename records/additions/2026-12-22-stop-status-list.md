# 2026-12-22 mergeguard status, stop, list (점검 문서 1-3)

- `mergeguard start`는 터미널을 붙잡고, 다른 창에서 끄거나 켜져 있는지 볼 방법이 없었다. 등록한 프로젝트 ID도 터미널에서 볼 수 없었다.
- 서버가 준비되면 작업 폴더의 data/server.json에 프로세스 번호, 포트, 주소, 판을 적고 꺼질 때 지운다(ServerInfoFile).
- `status`: 적힌 프로세스가 살아 있는 java면 주소와 판을 보이고 0, 아니면 남은 파일을 지우고 1.
- `stop`: 그 프로세스를 끄고(맥, 리눅스는 TERM으로 정상 종료, 윈도우는 Stop-Process) 30초까지 기다린다. 번호가 다른 프로그램에 다시 쓰였으면 끄지 않는다.
- `list`: 등록한 프로젝트의 id, 이름, 저장소 경로. Cli.java에는 이 명령 하나만 더했다(GitHub Action 작업도 Cli.java를 고친다).
- uninstall과 update는 더하지 않았다. 새 판은 설치를 다시 하고, 지우기는 INSTALL.md의 폴더를 지운다.
- 시험: ServerInfoFileTest, RealUseCliTest(list), release.yml(리눅스)과 windows.yml에서 다른 창으로 켠 서버를 status로 찾고 stop으로 끈다.
