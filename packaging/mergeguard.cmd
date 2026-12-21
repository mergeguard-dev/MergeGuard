@echo off
rem MergeGuard 설치본의 윈도우용 명령. 하는 일은 같은 폴더의 mergeguard.ps1 에 있다.
rem PowerShell 7 창에서 부르면 모듈 경로가 7의 것으로 넘어와 5.1이 기본 명령을 못 찾는다. 비워 두면 5.1이 기본값을 쓴다.
setlocal
set "PSModulePath="
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0mergeguard.ps1" %*
exit /b %ERRORLEVEL%
