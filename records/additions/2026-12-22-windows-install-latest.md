# 2026-12-22 윈도우 설치 두 줄이 최신 판을 찾지 못하던 것

- 실제 Windows 10 PC(PowerShell 5.1, 관리자 창, C:\Windows\System32)에서 README의 두 줄이 install.ps1의 "최신 판을 찾지 못했습니다"로 멈췄다. 같은 때 macOS의 curl로는 `releases/latest`가 `tag/v0.11.0`으로 넘겨 주는 것을 확인했다. 그 PC에서 무엇이 실패했는지는 오류를 삼키던 코드라 알 수 없었다(Invoke-WebRequest HEAD의 넘겨주기 처리로 추정).
- 릴리스 때 release.yml이 install.ps1의 자리표시에 그 판을 적는다. 릴리스에서 받은 install.ps1은 최신 판을 찾지 않는다.
- 판이 적히지 않은 install.ps1(저장소의 것)은 세 가지로 차례로 찾는다: 넘겨 가지 않고 읽는 Location 머리글, GitHub API, 넘겨 간 뒤의 주소. 모두 실패하면 각각의 이유를 보여 준다.
- windows.yml에 판 없이 설치하는 단계(PowerShell 5.1)를, install-latest-windows.yml에 README의 두 줄을 System32에서 그대로 돌리는 검사(릴리스 때, 밤마다)를 더했다.
- 이미 올린 0.11.0의 install.ps1은 고쳐지지 않는다. 고친 파일이 사용자에게 가려면 새 판(0.11.1)을 올려야 한다.
