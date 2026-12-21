@echo off
rem MergeGuard 설치본의 윈도우용 명령. 하는 일은 같은 폴더의 mergeguard.ps1 에 있다.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0mergeguard.ps1" %*
exit /b %ERRORLEVEL%
