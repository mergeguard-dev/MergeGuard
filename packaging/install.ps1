# MergeGuard 윈도우 설치. 실행 묶음을 풀어 %LOCALAPPDATA%\MergeGuard\<판> 에 두고 %LOCALAPPDATA%\MergeGuard\bin\mergeguard.cmd 를 만든다.
#   install.ps1                        최신 판을 GitHub Releases에서 받아 설치
#   install.ps1 -Version 0.9.0         그 판을 받아 설치
#   install.ps1 -From 묶음.tar.gz       이미 받은 묶음으로 설치 (옆에 .sha256 이 있으면 대조한다)
#   install.ps1 -NoPath                사용자 PATH를 바꾸지 않는다
# 바꿀 수 있는 것: MERGEGUARD_PREFIX(설치 폴더), MERGEGUARD_BIN(명령을 둘 폴더), MERGEGUARD_REPO(owner/name)
# 지우려면 %LOCALAPPDATA%\MergeGuard 폴더를 지운다. 등록한 프로젝트와 기록은 %USERPROFILE%\.mergeguard 에 있다.
param([string]$From = '', [string]$Version = '', [switch]$NoPath)
$ErrorActionPreference = 'Stop'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }
$Repo = if ($env:MERGEGUARD_REPO) { $env:MERGEGUARD_REPO } else { 'mergeguard-dev/MergeGuard' }
$Prefix = if ($env:MERGEGUARD_PREFIX) { $env:MERGEGUARD_PREFIX } else { Join-Path $env:LOCALAPPDATA 'MergeGuard' }
$Bin = if ($env:MERGEGUARD_BIN) { $env:MERGEGUARD_BIN } else { Join-Path $Prefix 'bin' }
$Version = $Version -replace '^v', ''
# 판 이름은 폴더 이름과 받는 주소에 그대로 쓰인다. 숫자.숫자.숫자 꼴(뒤에 -dev.12 같은 꼬리)만 받는다.
# ".." 이나 "." 같은 값이 통과하면 설치 폴더의 바깥을 지우거나 덮어쓸 수 있다.
$VersionRe = '\A[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z]+(\.[0-9A-Za-z]+)*)?\z'
if ($Version -and ($Version -notmatch $VersionRe)) { [Console]::Error.WriteLine("판 이름이 이상합니다: $Version (예: 0.9.0)"); exit 64 }

$Tmp = Join-Path ([System.IO.Path]::GetTempPath()) ("mergeguard-install-" + [System.Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $Tmp | Out-Null
try {
    if (-not $From) {
        if (-not $Version) {
            # 최신 릴리스 주소는 .../releases/latest 가 .../releases/tag/v<판> 으로 넘겨 준다.
            try {
                $r = Invoke-WebRequest -UseBasicParsing -Method Head -Uri "https://github.com/$Repo/releases/latest"
                $u = $r.BaseResponse.ResponseUri
                if (-not $u) { $u = $r.BaseResponse.RequestMessage.RequestUri }
                if ("$u" -match '/tag/v([0-9A-Za-z.-]+)$' -and $Matches[1] -match $VersionRe) { $Version = $Matches[1] }
            } catch { }
            if (-not $Version) { throw '최신 판을 찾지 못했습니다. -Version 으로 판을 적거나 -From 으로 받은 묶음을 주세요' }
        }
        $File = "mergeguard-$Version.tar.gz"
        $Url = "https://github.com/$Repo/releases/download/v$Version"
        Write-Host "MergeGuard $Version 을 받습니다..."
        try {
            Invoke-WebRequest -UseBasicParsing -Uri "$Url/$File" -OutFile (Join-Path $Tmp $File)
            Invoke-WebRequest -UseBasicParsing -Uri "$Url/$File.sha256" -OutFile (Join-Path $Tmp "$File.sha256")
        } catch { throw "받지 못했습니다: $Url/$File" }
        $From = Join-Path $Tmp $File
    }
    if (-not (Test-Path -LiteralPath $From -PathType Leaf)) { throw "묶음 파일이 없습니다: $From" }
    if (Test-Path -LiteralPath "$From.sha256") {
        $want = ((Get-Content -LiteralPath "$From.sha256" -Raw).Trim() -split '\s+')[0].ToLower()
        $got = (Get-FileHash -Algorithm SHA256 -LiteralPath $From).Hash.ToLower()
        if ($want -ne $got) { throw '받은 파일이 손상됐습니다(sha256 불일치). 다시 받으세요' }
    } else {
        Write-Warning "$From.sha256 이 없어 파일을 대조하지 못했습니다"
    }

    $X = Join-Path $Tmp 'x'
    New-Item -ItemType Directory -Force -Path $X | Out-Null
    # 윈도우 10부터 들어 있는 tar 를 쓴다.
    & "$env:SystemRoot\System32\tar.exe" -xzf $From -C $X
    if ($LASTEXITCODE -ne 0) { throw "묶음을 풀지 못했습니다: $From" }
    $Src = Get-ChildItem -LiteralPath $X -Directory -Filter 'mergeguard-*' | Select-Object -First 1
    if (-not $Src -or -not (Test-Path (Join-Path $Src.FullName 'bin\mergeguard.cmd')) -or -not (Test-Path (Join-Path $Src.FullName 'VERSION'))) {
        throw "윈도우용 명령이 든 MergeGuard 묶음이 아닙니다: $From"
    }
    $Version = (Get-Content (Join-Path $Src.FullName 'VERSION') -Raw).Trim()
    if ($Version -notmatch $VersionRe) { throw "묶음의 판 이름이 이상합니다: $Version. 설치하지 않습니다" }
    New-Item -ItemType Directory -Force -Path $Prefix, $Bin | Out-Null
    $Dest = Join-Path $Prefix $Version
    # 한 번 더: 지우고 옮길 곳이 설치 폴더 바로 아래여야 한다.
    $destParent = (Split-Path -Parent ([System.IO.Path]::GetFullPath($Dest))).TrimEnd('\')
    if ($destParent -ne ([System.IO.Path]::GetFullPath($Prefix)).TrimEnd('\')) { throw "설치할 곳이 설치 폴더 밖입니다: $Dest" }
    if (Test-Path -LiteralPath $Dest) { Remove-Item -LiteralPath $Dest -Recurse -Force }
    Move-Item -LiteralPath $Src.FullName -Destination $Dest
    # 판이 바뀌어도 같은 명령으로 부르도록 얇은 명령 파일을 둔다.
    $shim = "@echo off`r`ncall `"$Dest\bin\mergeguard.cmd`" %*`r`nexit /b %ERRORLEVEL%`r`n"
    [System.IO.File]::WriteAllText((Join-Path $Bin 'mergeguard.cmd'), $shim, (New-Object System.Text.UTF8Encoding($false)))

    Write-Host "설치했습니다: $Dest"
    $userPath = [Environment]::GetEnvironmentVariable('Path', 'User')
    if (-not (($userPath -split ';') -contains $Bin)) {
        if ($NoPath) {
            Write-Host "명령을 바로 쓰려면 PATH에 더하세요: $Bin"
        } else {
            [Environment]::SetEnvironmentVariable('Path', (($userPath.TrimEnd(';') + ';' + $Bin).TrimStart(';')), 'User')
            Write-Host "사용자 PATH에 $Bin 을 더했습니다. 새 터미널부터 mergeguard 명령을 쓸 수 있습니다"
        }
    }
    if (-not (Get-Command java -ErrorAction SilentlyContinue)) { Write-Host 'Java 21 이상이 필요합니다 (예: winget install EclipseAdoptium.Temurin.21.JDK)' }
    if (-not (Get-Command git -ErrorAction SilentlyContinue)) { Write-Host 'Git이 필요합니다 (예: winget install Git.Git)' }
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { Write-Host '점검에는 Docker Desktop이 필요합니다. 없으면 mergeguard start --mergeguard.isolation=process 로 시작할 수 있습니다(격리가 약해집니다)' }
    Write-Host '시작: mergeguard start   그다음 http://127.0.0.1:8080'
} finally {
    Remove-Item -LiteralPath $Tmp -Recurse -Force -ErrorAction SilentlyContinue
}
