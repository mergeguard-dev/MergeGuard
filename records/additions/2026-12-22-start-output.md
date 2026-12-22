# 2026-12-22 켤 때의 터미널 출력 (점검 문서 1-2, 1-4, 1-5)

- 1-2: 로캘이 UTF-8이 아니면(LANG이 비어 있는 ssh, Docker, 최소 설치 리눅스) 한글이 ???로 깨졌다. 맥과 리눅스 실행 스크립트(설치본, 소스 폴더)의 java에 -Dfile.encoding, -Dstdout.encoding, -Dstderr.encoding=UTF-8을 넘긴다. 윈도우는 이미 넘기고 있었다.
- 1-4: 설치본(dist)으로 켤 때 Spring 로고와 INFO 로그를 끄고(경고, 오류, MergeGuard 자신의 로그는 그대로), 준비되면 "MergeGuard가 켜졌습니다: http://127.0.0.1:<포트>" 한 줄을 낸다(ReadyLine).
- 1-5: 리눅스에서도 "Docker Desktop을 설치해 켜세요"라고 했다. 리눅스에서는 엔진 켜기(sudo systemctl start docker)와 docker 그룹 권한을 안내한다(install.sh, mergeguard start).
- release.yml에서 켜졌다는 줄과 로고가 없는 것, 로캘을 지운 채 한글이 깨지지 않는 것을 본다.
