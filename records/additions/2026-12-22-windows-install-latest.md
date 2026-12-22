# 2026-12-22 윈도우 설치 두 줄이 최신 판을 찾지 못하던 것

- 실제 Windows 10 PC(PowerShell 5.1, 관리자 창, C:\Windows\System32)에서 README의 두 줄이 install.ps1의 "최신 판을 찾지 못했습니다"로 멈췄다.
- 원인: `"$u" -match '/tag/v(...)$' -and $Matches[1] -match $VersionRe`에서 두 번째 -match가 $Matches를 덮어썼다. VersionRe의 1번 묶음은 `-dev.12` 같은 꼬리라 0.11.0에서는 비어 있고, 그래서 $Version이 늘 빈 값이었다. PC나 네트워크와 상관없이 판을 적지 않으면 늘 실패했다. 이 잘못은 통합 검토에서 찾았다.
- 고침: 읽은 태그를 변수에 먼저 담고 검사한다. 릴리스 때 release.yml이 install.ps1의 자리표시에 그 판을 적으므로 릴리스에서 받은 install.ps1은 찾기를 하지 않는다(그 판에 고정). 판이 적히지 않은 install.ps1은 Location 머리글, GitHub API, 넘겨 간 주소 순으로 찾고, 모두 실패하면 각각의 이유를 보여 준다.
- 시험: windows.yml에서 세 길을 하나씩만 켜서(MERGEGUARD_TEST_LOOKUP) 각각 최신 판을 찾는지 보고, 판 없이 설치하는 단계를 돈다. install-latest-windows.yml은 README의 두 줄을 System32에서 그대로 돌린다. 밤마다, 그리고 release.yml이 릴리스를 올린 뒤에 부른다(GITHUB_TOKEN으로 만든 릴리스는 release 이벤트로 다른 워크플로를 깨우지 않는다).
- 이미 올린 0.11.0의 install.ps1은 고쳐지지 않는다. 고친 파일이 사용자에게 가려면 새 판(0.11.1)을 올려야 한다. 그때까지는 `-Version 0.11.0`으로 우회한다.
- 같은 PC에서 `-Version 0.11.0`으로 설치한 뒤 같은 창의 `mergeguard start`가 "인식되지 않습니다"로 멈췄다. `powershell -File`로 돌린 설치 스크립트는 따로 뜬 프로세스라 부른 창의 PATH를 바꾸지 못한다. README를 세 줄로 바꿨다: 스크립트를 `%TEMP%`에 받아 돌리고(System32에 남지 않게), 셋째 줄 `$env:Path += ";$env:LOCALAPPDATA\MergeGuard\bin"`로 그 창의 PATH에 더한다. `irm | iex`나 점 소싱은 스크립트의 `exit`가 사용자의 창을 닫고 `$ErrorActionPreference` 같은 설정이 창에 남아서 쓰지 않았다. install-latest-windows.yml은 README의 세 줄을 그대로 돌린 뒤 같은 세션에서 `mergeguard`가 찾아지는지 본다.
