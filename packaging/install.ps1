# MergeGuard 윈도우 설치. 실행 묶음을 풀어 %LOCALAPPDATA%\MergeGuard\<판> 에 두고 %LOCALAPPDATA%\MergeGuard\bin\mergeguard.cmd 를 만든다.
#   install.ps1                        최신 판을 GitHub Releases에서 받아 설치
#   install.ps1 -Version 0.9.0         그 판을 받아 설치
#   install.ps1 -From 묶음.tar.gz       이미 받은 묶음으로 설치 (옆에 .sha256 이 있으면 대조한다)
#   install.ps1 -NoPath                사용자 PATH를 바꾸지 않는다
#   install.ps1 -NoJava                Java 21이 없어도 받지 않는다
#   install.ps1 -NoStart               다 설치한 뒤 "지금 켤까요?"를 묻지 않는다
# 사람이 터미널에서 직접 돌릴 때만 묻는다(Git이 없으면 지금 설치할지, 다 끝나면 지금 켤지). 스크립트나 CI에서는 묻지 않고 안내만 한다.
# Java 21 이상이 없으면 Eclipse Temurin JDK 21(약 200MB)을 설치 폴더 안에 받아 MergeGuard만 쓰게 한다. 이 PC의 다른 Java는 건드리지 않는다.
# 바꿀 수 있는 것: MERGEGUARD_PREFIX(설치 폴더), MERGEGUARD_BIN(명령을 둘 폴더), MERGEGUARD_REPO(owner/name)
# 지우려면 %LOCALAPPDATA%\MergeGuard 폴더를 지운다. 등록한 프로젝트와 기록은 %USERPROFILE%\.mergeguard 에 있다.
param([string]$From = '', [string]$Version = '', [switch]$NoPath, [switch]$NoJava, [switch]$NoStart)
# PowerShell 7 창에서 이 스크립트를 powershell(5.1)로 부르면 모듈 경로가 7의 것으로 넘어와 Get-FileHash 같은 기본 명령을 못 찾는다.
# 5.1에서는 모듈 경로를 5.1의 기본값으로 되돌린다.
if ($PSVersionTable.PSVersion.Major -lt 6) {
    $env:PSModulePath = @(
        (Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'WindowsPowerShell\Modules'),
        (Join-Path $env:ProgramFiles 'WindowsPowerShell\Modules'),
        (Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\Modules')
    ) -join ';'
}
$ErrorActionPreference = 'Stop'
# 사람이 터미널에서 직접 돌리는지. 아니면(입력을 돌려 받음, CI) 묻지 않는다.
$Interactive = (-not [Console]::IsInputRedirected) -and [Environment]::UserInteractive -and (-not $env:CI)
# Enter의 뜻을 물음마다 정한다. 무언가를 설치하는 물음은 Enter가 "아니요"다.
function Ask-Yes([string]$Question, [bool]$EnterMeansYes = $true) {
    if (-not $Interactive) { return $false }
    $a = "$(Read-Host ($Question + $(if ($EnterMeansYes) { ' [Y/n]' } else { ' [y/N]' })))".Trim()
    if ($a -eq '') { return $EnterMeansYes }
    return ($a -match '^(?i:y|yes|예|네)$')
}
# 윈도우의 tar.exe는 인자로 받은 경로를 시스템 코드 페이지로 바꿔 읽어, 그 코드 페이지에 없는 글자(영문 윈도우의 한글 등)가 든 경로는 열지 못한다.
# 그래서 압축 파일을 풀 폴더 안에 짧은 영문 이름으로 복사하고, 그 폴더로 들어가 상대 경로로만 부른다.
function Expand-Tar([string]$Archive, [string]$Into, [string]$Flags) {
    $name = '.mg-archive'
    Copy-Item -LiteralPath $Archive -Destination (Join-Path $Into $name) -Force
    Push-Location -LiteralPath $Into
    try {
        & "$env:SystemRoot\System32\tar.exe" $Flags $name | Out-Host
        return ($LASTEXITCODE -eq 0)
    } finally {
        Pop-Location
        Remove-Item -LiteralPath (Join-Path $Into $name) -Force -ErrorAction SilentlyContinue
    }
}
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }
try { [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12 } catch { }
$Repo = if ($env:MERGEGUARD_REPO) { $env:MERGEGUARD_REPO } else { 'mergeguard-dev/MergeGuard' }
$Prefix = if ($env:MERGEGUARD_PREFIX) { $env:MERGEGUARD_PREFIX } else { Join-Path $env:LOCALAPPDATA 'MergeGuard' }
$Bin = if ($env:MERGEGUARD_BIN) { $env:MERGEGUARD_BIN } else { Join-Path $Prefix 'bin' }
$Version = $Version -replace '^v', ''
# 판 이름은 폴더 이름과 받는 주소에 그대로 쓰인다. 숫자.숫자.숫자 꼴(뒤에 -dev.12 같은 꼬리)만 받는다.
# ".." 이나 "." 같은 값이 통과하면 설치 폴더의 바깥을 지우거나 덮어쓸 수 있다.
$VersionRe = '\A[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z]+(\.[0-9A-Za-z]+)*)?\z'
# 릴리스에 올린 install.ps1에는 릴리스 때 그 판이 적힌다(release.yml). 그러면 최신 판을 찾으러 GitHub에 묻지 않는다.
# 저장소의 이 파일에는 자리표시만 있어서, 아래에서 최신 판을 찾는다.
$Embedded = '@MERGEGUARD_RELEASE_VERSION@'
if (-not $Version -and -not $From -and $Embedded -match $VersionRe) { $Version = $Embedded }
if ($Version -and ($Version -notmatch $VersionRe)) { [Console]::Error.WriteLine("판 이름이 이상합니다: $Version (예: 0.9.0)"); exit 64 }

$Tmp = Join-Path ([System.IO.Path]::GetTempPath()) ("mergeguard-install-" + [System.Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $Tmp | Out-Null
try {
    if (-not $From) {
        if (-not $Version) {
            # 세 가지로 차례로 찾는다. 하나가 막혀도(윈도우 PowerShell 5.1의 넘겨주기 처리, 프록시, API 한도) 다음 것으로 간다.
            $why = @()
            # 시험용: MERGEGUARD_TEST_LOOKUP=location|api|redirect 이면 그 길 하나로만 찾고, 찾은 판을 찍고 끝낸다(설치하지 않는다).
            $only = "$env:MERGEGUARD_TEST_LOOKUP"
            # 1) .../releases/latest 가 넘겨 주는 주소(Location)를 넘겨 가지 않고 읽는다.
            if (-not $only -or $only -eq 'location') { try {
                $q = [System.Net.HttpWebRequest]::Create("https://github.com/$Repo/releases/latest")
                $q.Method = 'HEAD'; $q.AllowAutoRedirect = $false; $q.UserAgent = 'mergeguard-install'; $q.Timeout = 30000
                $res = $q.GetResponse()
                try { $loc = $res.Headers['Location'] } finally { $res.Close() }
                $tag = if ("$loc" -match '/tag/v([0-9A-Za-z.-]+)$') { $Matches[1] } else { '' }
                if ($tag -match $VersionRe) { $Version = $tag } else { $why += "releases/latest: Location=$loc" }
            } catch { $why += "releases/latest: $($_.Exception.Message)" } }
            # 2) GitHub API의 최신 릴리스
            if (-not $Version -and (-not $only -or $only -eq 'api')) {
                try {
                    $j = Invoke-RestMethod -UseBasicParsing -Uri "https://api.github.com/repos/$Repo/releases/latest" -Headers @{ 'User-Agent' = 'mergeguard-install'; 'Accept' = 'application/vnd.github+json' }
                    $t = "$($j.tag_name)" -replace '^v', ''
                    if ($t -match $VersionRe) { $Version = $t } else { $why += "api: tag_name=$($j.tag_name)" }
                } catch { $why += "api: $($_.Exception.Message)" }
            }
            # 3) 넘겨 간 뒤의 주소
            if (-not $Version -and (-not $only -or $only -eq 'redirect')) {
                try {
                    $r = Invoke-WebRequest -UseBasicParsing -Uri "https://github.com/$Repo/releases/latest" -UserAgent 'mergeguard-install'
                    $u = $r.BaseResponse.ResponseUri
                    if (-not $u) { $u = $r.BaseResponse.RequestMessage.RequestUri }
                    $tag = if ("$u" -match '/tag/v([0-9A-Za-z.-]+)$') { $Matches[1] } else { '' }
                    if ($tag -match $VersionRe) { $Version = $tag } else { $why += "redirect: $u" }
                } catch { $why += "redirect: $($_.Exception.Message)" }
            }
            if (-not $Version) {
                throw ("최신 판을 찾지 못했습니다. -Version 으로 판을 적거나(예: -Version 0.11.1) -From 으로 받은 묶음을 주세요.`n" + ($why -join "`n"))
            }
            Write-Host "최신 판: $Version"
            if ($only) { Write-Output "latest=$Version"; exit 0 }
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
    if (-not (Expand-Tar $From $X '-xzf')) { throw "묶음을 풀지 못했습니다: $From" }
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
    # 이 스크립트 안(그리고 여기서 켜는 mergeguard)에서도 명령을 찾게 한다. 이 스크립트를 부른 창의 PATH는 바꾸지 못한다(README의 셋째 줄이 그 일을 한다).
    if (-not $NoPath -and -not ((($env:Path -split ';') | ForEach-Object { $_.TrimEnd('\') }) -contains $Bin.TrimEnd('\'))) { $env:Path = $env:Path.TrimEnd(';') + ';' + $Bin }

    # Java 21 이상이 있는지 본다. 없으면 Temurin JDK 21을 설치 폴더에 받는다(관리자 권한 없이, sha256 대조).
    function Get-JavaMajor([string]$Exe) {
        $ErrorActionPreference = 'Continue'
        $props = (& $Exe -XshowSettings:properties -version 2>&1 | Out-String)
        if ($props -match 'java\.specification\.version = (\d+)') { return [int]$Matches[1] }
        return 0
    }
    $marker = Join-Path $Prefix 'java-home'
    $haveJava = [bool](Get-Command java -ErrorAction SilentlyContinue) -and ((Get-JavaMajor 'java') -ge 21)
    if (-not $haveJava -and (Test-Path -LiteralPath $marker)) {
        $exe = Join-Path (Get-Content -LiteralPath $marker -Raw).Trim() 'bin\java.exe'
        $haveJava = (Test-Path -LiteralPath $exe) -and ((Get-JavaMajor $exe) -ge 21)
    }
    if (-not $haveJava) {
        if ($NoJava) {
            Write-Host 'Java 21 이상이 필요합니다 (예: winget install EclipseAdoptium.Temurin.21.JDK)'
        } else {
            try {
                $arch = if ($env:PROCESSOR_ARCHITECTURE -eq 'ARM64') { 'aarch64' } else { 'x64' }
                # 받을 JDK는 판과 sha256을 여기 고정한다. 파일은 GitHub의 adoptium 릴리스에서 받고 해시는 이 스크립트가 들고 있으므로,
                # 받는 곳의 파일이 바뀌면 설치하지 않는다. 판을 올릴 때는 이 표와 install.sh의 표를 함께 고친다.
                $pins = @{
                    'x64'     = @('jdk-21.0.13.1+2', 'OpenJDK21U-jdk_x64_windows_hotspot_21.0.13.1_2.zip', 'bbebea1469996b276683c9299c227b294f85c847039c82633218186a4ad4fbf2')
                    'aarch64' = @('jdk-21.0.12.1+1', 'OpenJDK21U-jdk_aarch64_windows_hotspot_21.0.12.1_1.zip', 'ccf2e51f527d542a70ba5794a600d3aac04b4e967950e227834c7566cb1bec7b')
                }
                $rel, $name, $sum = $pins[$arch]
                $link = "https://github.com/adoptium/temurin21-binaries/releases/download/$($rel.Replace('+', '%2B'))/$name"
                $zip = Join-Path $Tmp 'jdk.zip'
                $ProgressPreference = 'SilentlyContinue'
                # MERGEGUARD_JDK_ARCHIVE: 이미 받아 둔 파일이 있으면 그것을 쓰고, 없으면 받은 파일을 그 자리에 남긴다(CI가 다시 받지 않게).
                $kept = $env:MERGEGUARD_JDK_ARCHIVE
                $usedKept = $false
                if ($kept -and (Test-Path -LiteralPath $kept) -and ((Get-FileHash -Algorithm SHA256 -LiteralPath $kept).Hash.ToLower() -eq $sum)) {
                    $usedKept = $true
                    Write-Host "Java 21이 없어 받아 둔 Eclipse Temurin JDK($rel)를 씁니다. 이 PC의 다른 Java는 건드리지 않습니다..."
                    Copy-Item -LiteralPath $kept -Destination $zip
                } else {
                    Write-Host "Java 21이 없어 Eclipse Temurin JDK($rel)를 받습니다(약 200MB). 이 PC의 다른 Java는 건드리지 않습니다..."
                    Invoke-WebRequest -UseBasicParsing -Uri $link -OutFile $zip
                }
                if ((Get-FileHash -Algorithm SHA256 -LiteralPath $zip).Hash.ToLower() -ne $sum) { throw '받은 JDK가 고정해 둔 것과 다릅니다(sha256 불일치)' }
                if ($kept -and -not $usedKept) {
                    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $kept) | Out-Null
                    Copy-Item -LiteralPath $zip -Destination $kept -Force
                }
                $jdkDir = Join-Path $Prefix 'jdk-21'
                # 새 JDK를 옆에 다 풀고 실행까지 해 본 다음에 옛 폴더와 바꾼다. 도중에 실패해도 쓰던 Java는 남는다.
                $newDir = "$jdkDir.new"
                if (Test-Path -LiteralPath $newDir) { Remove-Item -LiteralPath $newDir -Recurse -Force }
                New-Item -ItemType Directory -Force -Path $newDir | Out-Null
                try {
                    if (-not (Expand-Tar $zip $newDir '-xf')) { throw 'JDK를 풀지 못했습니다' }
                    $fresh = Get-ChildItem -LiteralPath $newDir -Recurse -Filter 'java.exe' | Where-Object { $_.Directory.Name -eq 'bin' } | Select-Object -First 1
                    if (-not $fresh -or (Get-JavaMajor $fresh.FullName) -lt 21) { throw '받은 JDK를 실행하지 못했습니다' }
                } catch {
                    Remove-Item -LiteralPath $newDir -Recurse -Force -ErrorAction SilentlyContinue
                    throw
                }
                if (Test-Path -LiteralPath $jdkDir) { Remove-Item -LiteralPath $jdkDir -Recurse -Force }
                Move-Item -LiteralPath $newDir -Destination $jdkDir
                $javaExe = Get-ChildItem -LiteralPath $jdkDir -Recurse -Filter 'java.exe' | Where-Object { $_.Directory.Name -eq 'bin' } | Select-Object -First 1
                if (-not $javaExe) { throw '받은 JDK를 찾지 못했습니다' }
                [System.IO.File]::WriteAllText($marker, $javaExe.Directory.Parent.FullName, (New-Object System.Text.UTF8Encoding($false)))
                Write-Host "Java를 받아 두었습니다: $($javaExe.Directory.Parent.FullName)"
            } catch {
                Write-Host "Java를 받지 못했습니다($($_.Exception.Message)). Java 21 이상을 직접 설치해 주세요 (예: winget install EclipseAdoptium.Temurin.21.JDK)"
            }
        }
    }
    # Git이 이 창의 PATH에 없어도 찾는다. Git을 방금 설치한 창은 PATH가 아직 옛것이라 git 명령이 없다고 나온다.
    # 돌려주는 값: 이미 PATH에 있으면 빈 문자열, 다른 곳에서 찾으면 git.exe가 든 폴더, 못 찾으면 $null.
    function Find-GitDir {
        if (Get-Command git -ErrorAction SilentlyContinue) { return '' }
        # 자동 검사가 "못 찾은 경우"를 볼 때만 쓴다.
        if ($env:MERGEGUARD_TEST_NO_GIT_SEARCH) { return $null }
        $dirs = @()
        # 새 터미널이 쓰게 될 PATH(레지스트리에 저장된 값)
        foreach ($scope in 'User', 'Machine') {
            $p = [Environment]::GetEnvironmentVariable('Path', $scope)
            if ($p) { $dirs += ($p -split ';') }
        }
        # Git for Windows가 적어 두는 설치 위치
        foreach ($key in 'HKLM:\SOFTWARE\GitForWindows', 'HKCU:\SOFTWARE\GitForWindows', 'HKLM:\SOFTWARE\WOW6432Node\GitForWindows') {
            try {
                $ip = (Get-ItemProperty -Path $key -ErrorAction Stop).InstallPath
                if ($ip) { $dirs += (Join-Path $ip 'cmd') }
            } catch { }
        }
        # 기본 설치 폴더
        $bases = @($env:ProgramFiles, ${env:ProgramFiles(x86)}, $env:ProgramW6432)
        if ($env:LOCALAPPDATA) { $bases += (Join-Path $env:LOCALAPPDATA 'Programs') }
        foreach ($base in $bases) { if ($base) { $dirs += (Join-Path $base 'Git\cmd') } }
        foreach ($d in $dirs) {
            try {
                $d = [Environment]::ExpandEnvironmentVariables("$d".Trim().Trim('"'))
                if ($d -and [System.IO.Path]::IsPathRooted($d) -and (Test-Path -LiteralPath (Join-Path $d 'git.exe') -PathType Leaf)) { return $d }
            } catch { }
        }
        return $null
    }
    $gitDir = Find-GitDir
    if ($null -eq $gitDir -and (Get-Command winget -ErrorAction SilentlyContinue) -and (Ask-Yes 'Git이 없습니다. MergeGuard는 저장소를 읽을 때 Git을 씁니다. 지금 winget으로 Git을 설치할까요? 설치하려면 y' $false)) {
        # winget이 약관과 관리자 권한을 직접 묻는다. 끝나면 이 창의 PATH는 옛것이어도 설치 위치에서 다시 찾는다.
        $ErrorActionPreference = 'Continue'
        & winget install --id Git.Git -e --source winget
        $ErrorActionPreference = 'Stop'
        $gitDir = Find-GitDir
    }
    if ($null -eq $gitDir) {
        Write-Host 'Git을 찾지 못했습니다. MergeGuard는 켜지고 화면과 설정도 열리지만, 저장소를 불러오거나 점검하려면 Git이 필요합니다.'
        Write-Host '  Git 설치: winget install Git.Git   (또는 https://git-scm.com/download/win)'
        Write-Host '  설치한 뒤에는 이 설치 스크립트를 다시 돌릴 필요 없이 MergeGuard를 다시 켜면 됩니다(새 창을 열 필요 없음).'
    } elseif ($gitDir) {
        Write-Host "Git을 찾았습니다: $gitDir (이 창의 PATH에는 아직 없지만 mergeguard가 직접 찾아 씁니다)"
    }
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        Write-Host 'Docker Desktop이 없습니다. 없어도 켜집니다. 처음 켤 때 "약한 격리로 점검할까요?"를 한 번 묻습니다.'
        Write-Host '  yes: Docker 없이 점검합니다. 점검하는 앱이 이 PC의 프로세스로 돌아 네트워크, 파일, 자원에 제한이 없으니 믿을 수 있는 저장소에만 쓰세요.'
        Write-Host '  Enter: 켜기만 하고 점검은 막아 둡니다. 나중에 화면 위 알림에서 확인할 수 있습니다.'
        Write-Host '  컨테이너로 격리하려면: winget install Docker.DockerDesktop 로 설치하고 Docker Desktop을 켠 뒤 MergeGuard를 다시 시작하세요.'
    }
    # Git이 없어도 켠다. 화면이 Git이 필요하다고 알린다
    $startNow = (-not $NoStart) -and (Ask-Yes '지금 MergeGuard를 켤까요? (브라우저가 열립니다. 끌 때는 이 창에서 Ctrl+C)')
    if ($startNow) {
        # 이 창의 PATH는 설치 전 것이라 mergeguard 명령을 아직 모를 수 있다. 만든 명령 파일을 직접 부른다.
        Write-Host '다음부터는 새 터미널을 열고 mergeguard start 로 켭니다.'
    } else {
        Write-Host '시작: mergeguard start   (브라우저가 http://127.0.0.1:8080 으로 열립니다)'
        # 이 스크립트를 부른 창의 PATH는 설치 전 것이다. README의 셋째 줄을 돌리지 않았으면 그 창은 mergeguard 명령을 아직 모른다.
        Write-Host '  이 창에서 "인식되지 않습니다"가 나오면 먼저 다음 줄을 돌리세요(새 창은 그대로 됩니다):'
        Write-Host "    `$env:Path += `";$Bin`""
    }
} finally {
    Remove-Item -LiteralPath $Tmp -Recurse -Force -ErrorAction SilentlyContinue
}
if ($startNow) {
    & (Join-Path $Bin 'mergeguard.cmd') start
    exit $LASTEXITCODE
}
