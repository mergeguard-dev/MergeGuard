# MergeGuard 설치본의 윈도우용 명령. 맥과 리눅스의 bin/mergeguard 와 같은 명령을 받는다.
#   mergeguard start [--server.port=8081] [--no-open]  서버와 화면을 켜고 브라우저로 연다 (Ctrl+C로 끔). 기본 http://127.0.0.1:8080
#   mergeguard status                                 켜져 있는지, 어느 주소인지
#   mergeguard stop                                   켜 둔 서버를 끈다 (다른 창에서 켠 것도)
#   mergeguard list                                   등록한 프로젝트 목록
#   mergeguard init [저장소 폴더] [--project-dir 폴더]   소스에서 API 주소를 찾아 연결 파일 뼈대 만들기
#   mergeguard register [id] [저장소 폴더] [--adapter adapter.json] [--title 이름]   빼면 지금 폴더를 그 이름으로 등록
#   mergeguard doctor [id]                            등록 상태 점검 (모두 정상 0, 남은 준비가 있으면 2)
#   mergeguard try <id> [브랜치 ...]                   연결 시험: 브랜치 하나만 띄워 요청과 관측이 되는지 확인
#   mergeguard draft-rule <id> <규칙.json>              직접 쓴 규칙을 초안으로 넣기 (승인은 따로)
#   mergeguard export <id> [저장소 폴더] [--workflow]   연결 파일과 승인한 규칙을 GitHub Action용 파일로 저장소에 쓰기
#   mergeguard check <id> <브랜치 A> <브랜치 B> [--input 입력.json] [--fixed 고친 브랜치]   터미널에서 점검 (위반이면 종료 코드 1)
#   mergeguard check <id> <브랜치 A> <브랜치 B> --inputs <입력 폴더>   입력 여러 개를 한 번에 점검 (--input을 여러 번 써도 된다)
#   mergeguard approve|reject <분석 ID> <제안 ID>       AI 제안 결정 (사람 터미널에서만)
#   mergeguard approve-rule|reject-rule <프로젝트 ID> <규칙 ID>
#   mergeguard version                                설치한 판과 폴더
# 등록한 프로젝트와 실행 기록은 %USERPROFILE%\.mergeguard 에 둔다(MERGEGUARD_HOME으로 바꿀 수 있다).
$ErrorActionPreference = 'Stop'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }
$env:MERGEGUARD_CWD = (Get-Location).Path
$App = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$env:MERGEGUARD_APP = $App
$Jar = Join-Path $App 'lib\mergeguard-server.jar'
$Data = if ($env:MERGEGUARD_HOME) { $env:MERGEGUARD_HOME } else { Join-Path $env:USERPROFILE '.mergeguard' }
# 한글이 깨지지 않게 자바의 출력도 UTF-8로 맞춘다.
$JavaOpts = @('-Dfile.encoding=UTF-8', '-Dstdout.encoding=UTF-8', '-Dstderr.encoding=UTF-8')

function Show-Usage {
    Get-Content -Encoding UTF8 (Join-Path $PSScriptRoot 'mergeguard.ps1') | Select-Object -Skip 1 -First 15 | ForEach-Object { $_ -replace '^# *', '' }
}

function Get-JavaMajor([string]$Exe) {
    $ErrorActionPreference = 'Continue'
    $props = (& $Exe -XshowSettings:properties -version 2>&1 | Out-String)
    if ($props -match 'java\.specification\.version = (\d+)') { return [int]$Matches[1] }
    return 0
}

# 이 PC의 Java가 21 이상이면 그것을 쓴다. 없거나 낮으면 설치 스크립트가 받아 둔 JDK를 쓴다.
function Assert-Java {
    $found = Get-Command java -ErrorAction SilentlyContinue
    if ($found -and (Get-JavaMajor 'java') -ge 21) { return }
    $marker = Join-Path (Split-Path $App -Parent) 'java-home'
    if (Test-Path -LiteralPath $marker) {
        $jdk = (Get-Content -LiteralPath $marker -Raw).Trim()
        $exe = Join-Path $jdk 'bin\java.exe'
        if ((Test-Path -LiteralPath $exe) -and (Get-JavaMajor $exe) -ge 21) {
            $env:JAVA_HOME = $jdk
            $env:Path = (Join-Path $jdk 'bin') + ';' + $env:Path
            return
        }
    }
    [Console]::Error.WriteLine('Java 21 이상이 필요합니다.')
    [Console]::Error.WriteLine('이 상황의 안내 코드는 START_JAVA_MISSING 입니다. 자세한 설명은 설치 폴더의 docs\INSTALL.md에 있습니다.')
    [Console]::Error.WriteLine('설치 스크립트(install.ps1)를 다시 실행하면 이 PC의 다른 Java를 건드리지 않고 받아 둡니다. 직접 설치해도 됩니다 (예: winget install EclipseAdoptium.Temurin.21.JDK)')
    exit 1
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

# Git을 찾아 이 실행의 PATH에 넣는다. 서버와 실행기가 git 명령을 이름으로 부르기 때문이다.
function Assert-Git {
    $dir = Find-GitDir
    if ($null -eq $dir) {
        [Console]::Error.WriteLine('Git을 찾지 못해 실행하지 않았습니다. MergeGuard는 저장소와 예제를 읽을 때 Git을 씁니다.')
        [Console]::Error.WriteLine('Git을 설치한 뒤 같은 명령을 다시 실행하세요 (예: winget install Git.Git). 설치한 창에서 바로 다시 실행해도 됩니다.')
        [Console]::Error.WriteLine('Git을 기본 위치가 아닌 곳에 설치했다면 새 터미널을 열어 다시 실행하세요.')
        exit 1
    }
    if ($dir) { $env:Path = $dir + ';' + $env:Path }
}

function Invoke-Jar([string[]]$JarArgs) {
    New-Item -ItemType Directory -Force -Path $Data | Out-Null
    Set-Location $Data
    $ErrorActionPreference = 'Continue'
    & java @JavaOpts -jar $Jar @JarArgs
    exit $LASTEXITCODE
}

$cmd = if ($args.Count -gt 0) { [string]$args[0] } else { '' }
$rest = @()
if ($args.Count -gt 1) { $rest = @($args[1..($args.Count - 1)] | ForEach-Object { [string]$_ }) }

# 켜 둔 서버의 정보. 서버가 켜질 때 데이터 폴더의 server.json에 적고 꺼질 때 지운다(ServerInfoFile.java).
$Info = Join-Path (Join-Path $Data 'data') 'server.json'
# 서버의 주소에 묻는다. 답이 없으면 $null
function Get-ServerAnswer($i) {
    try { return Invoke-RestMethod -UseBasicParsing -TimeoutSec 3 -Uri "$($i.url)/api/system" } catch { return $null }
}
# 적힌 프로세스가 아직 그 MergeGuard 서버면 그 정보를, 아니면 $null. 비정상 종료 뒤 번호가 다른 프로그램(다른 Java 포함)에 다시 쓰였으면 끄지 않는다.
# 서버가 응답하면 알려 준 번호가 맞아야 하고, 응답하지 않으면(멈춰 있을 때) 명령줄로 알아본다.
function Get-RunningServer {
    if (-not (Test-Path -LiteralPath $Info)) { return $null }
    try { $i = Get-Content -LiteralPath $Info -Raw | ConvertFrom-Json } catch { return $null }
    $p = Get-Process -Id ([int]$i.pid) -ErrorAction SilentlyContinue
    if (-not $p -or $p.ProcessName -notmatch '^javaw?$') { return $null }
    $sys = Get-ServerAnswer $i
    if ($sys -and $sys.pid) { if ([int]$sys.pid -eq [int]$i.pid) { return $i } else { return $null } }
    $line = ''
    try { $line = [string](Get-CimInstance Win32_Process -Filter "ProcessId=$([int]$i.pid)" -ErrorAction Stop).CommandLine } catch { }
    if ($line -match 'mergeguard-server\.jar.*--spring\.profiles\.active=dist') { return $i }
    return $null
}

switch -Regex ($cmd) {
    '^status$' {
        $i = Get-RunningServer
        if ($i) { Write-Output "켜져 있습니다: $($i.url)   (판 $($i.version), 프로세스 $($i.pid))"; exit 0 }
        Remove-Item -LiteralPath $Info -Force -ErrorAction SilentlyContinue
        Write-Output '꺼져 있습니다. 켜려면: mergeguard start'
        exit 1
    }
    '^stop$' {
        $i = Get-RunningServer
        if (-not $i) { Remove-Item -LiteralPath $Info -Force -ErrorAction SilentlyContinue; Write-Output '켜져 있는 MergeGuard가 없습니다'; exit 0 }
        Write-Output '끄는 중입니다. 돌고 있는 점검이 있으면 멈추고 띄운 것을 치웁니다...'
        # 윈도우에는 끝내 달라고 알리는 신호가 없어 Stop-Process는 뒷정리 없이 바로 끝낸다. 그래서 먼저 서버에 스스로 끄라고 부탁한다.
        $asked = $false
        try {
            $token = (Get-Content -LiteralPath (Join-Path (Join-Path $Data 'data') 'approval-token') -Raw).Trim()
            Invoke-RestMethod -UseBasicParsing -TimeoutSec 5 -Method Post -ContentType 'application/json' -Body '{}' -Headers @{ 'X-MergeGuard-Approval' = $token } -Uri "$($i.url)/api/system/stop" | Out-Null
            $asked = $true
        } catch { }
        if ($asked) { for ($n = 0; $n -lt 30 -and (Get-Process -Id ([int]$i.pid) -ErrorAction SilentlyContinue); $n++) { Start-Sleep -Seconds 1 } }
        if (Get-Process -Id ([int]$i.pid) -ErrorAction SilentlyContinue) {
            Write-Output '서버가 스스로 꺼지지 않아 강제로 끝냅니다. 돌던 점검이 있었다면 남은 것은 다음에 켤 때 치웁니다'
            Stop-Process -Id ([int]$i.pid) -Force -ErrorAction SilentlyContinue
        }
        for ($n = 0; $n -lt 30 -and (Get-Process -Id ([int]$i.pid) -ErrorAction SilentlyContinue); $n++) { Start-Sleep -Seconds 1 }
        if (Get-Process -Id ([int]$i.pid) -ErrorAction SilentlyContinue) { [Console]::Error.WriteLine("30초 안에 꺼지지 않았습니다(프로세스 $($i.pid)). 켠 창에서 Ctrl+C를 누르세요"); exit 1 }
        Remove-Item -LiteralPath $Info -Force -ErrorAction SilentlyContinue
        Write-Output '껐습니다'
        exit 0
    }
    '^list$' {
        Assert-Java
        Invoke-Jar @('list')
    }
    '^(version|--version|-v)$' {
        Write-Output ("MergeGuard " + (Get-Content (Join-Path $App 'VERSION') -Raw).Trim())
        Write-Output "설치 폴더: $App"
        Write-Output "작업 폴더: $Data"
        exit 0
    }
    '^start$' {
        Assert-Java
        # Git이 없어도 서버는 켠다. 화면과 설정, AI 연결은 쓸 수 있고, 저장소를 불러오거나 점검할 때 화면이 Git을 설치하라고 안내한다.
        $gitDir = Find-GitDir
        if ($null -eq $gitDir) {
            [Console]::Error.WriteLine('Git을 찾지 못했습니다. 화면과 설정은 열리지만 저장소를 불러오거나 점검하려면 Git이 필요합니다.')
            [Console]::Error.WriteLine('Git을 설치한 뒤 MergeGuard를 다시 시작하세요 (예: winget install Git.Git). 설치한 창에서 바로 다시 켜도 됩니다.')
            $env:MERGEGUARD_GIT_MISSING = '1'
        } else {
            if ($gitDir) { $env:Path = $gitDir + ';' + $env:Path }
            $env:MERGEGUARD_GIT_MISSING = $null
        }
        $port = 8080
        foreach ($a in $rest) {
            if ($a -like '--server.port=*') {
                # 포트 값은 아래에서 명령과 주소에 그대로 쓰이므로 숫자만 받는다.
                $v = $a.Substring('--server.port='.Length)
                if ($v -notmatch '^\d{1,5}$' -or [int]$v -lt 1 -or [int]$v -gt 65535) {
                    [Console]::Error.WriteLine("포트는 1에서 65535 사이의 숫자여야 합니다: $v")
                    exit 64
                }
                $port = [int]$v
            }
        }
        $busy = $false
        try { $busy = [bool](Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) } catch { }
        if ($busy) {
            [Console]::Error.WriteLine("$port 포트를 이미 쓰고 있습니다. MergeGuard가 이미 켜져 있는지 http://127.0.0.1:$port 에서 확인하세요")
            [Console]::Error.WriteLine('다른 포트로 켜려면: mergeguard start --server.port=8081')
            exit 1
        }
        $docker = $false
        if (Get-Command docker -ErrorAction SilentlyContinue) {
            $ErrorActionPreference = 'Continue'
            # 윈도우 컨테이너만 되는 Docker(OSType이 windows)는 리눅스 이미지를 못 띄우므로 없는 것으로 본다.
            $os = (& docker info --format '{{.OSType}}' 2>$null | Out-String).Trim()
            $docker = ($LASTEXITCODE -eq 0 -and $os -ne 'windows')
            $ErrorActionPreference = 'Stop'
        }
        $open = -not $env:MERGEGUARD_NO_OPEN
        if ($rest -contains '--no-open') { $open = $false; $rest = @($rest | Where-Object { $_ -ne '--no-open' }) }
        # confirm(확인을 묻는 방식)은 아래에서 터미널로 켰을 때만 이 스크립트가 고른다.
        if ($rest -contains '--mergeguard.isolation=confirm') {
            [Console]::Error.WriteLine('--mergeguard.isolation 에는 docker 또는 process 를 적으세요')
            exit 64
        }
        if (-not $docker) {
            $weak = '약한 격리에서는 점검하는 앱이 컨테이너 대신 이 PC의 프로세스로 돕니다. 네트워크, 이 PC의 파일, 자원 사용에 제한이 없고 DB 같은 함께 띄울 서비스는 쓸 수 없습니다. 믿을 수 있는 저장소에만 쓰세요.'
            $consent = Join-Path (Join-Path $Data 'data') 'weak-isolation.json'
            $iso = @($rest | Where-Object { $_ -like '--mergeguard.isolation=*' })
            if ($iso -contains '--mergeguard.isolation=process') {
                [Console]::Error.WriteLine("Docker 없이 약한 격리로 켭니다(--mergeguard.isolation=process). $weak")
            } elseif ($iso.Count -gt 0) {
                [Console]::Error.WriteLine('Docker가 꺼져 있거나 리눅스 컨테이너를 쓸 수 없습니다. Docker Desktop을 리눅스 컨테이너 방식으로 켠 뒤 다시 실행하세요 (안내 코드 START_DOCKER_OFF)')
                exit 1
            } elseif (-not [Console]::IsInputRedirected -and -not [Console]::IsErrorRedirected) {
                # 터미널에서 직접 켰을 때만 묻는다. 답은 작업 폴더에 적어 두고 다음부터는 묻지 않는다. 화면에서도 확인하거나 취소할 수 있다.
                if (Test-Path -LiteralPath $consent) {
                    [Console]::Error.WriteLine("Docker가 꺼져 있거나 리눅스 컨테이너를 쓸 수 없습니다. 전에 확인한 대로 약한 격리로 켭니다. $weak")
                    [Console]::Error.WriteLine("확인을 취소하려면 화면 위 알림의 `"확인 취소`"를 누르거나 이 파일을 지우세요: $consent")
                } else {
                    [Console]::Error.WriteLine("Docker가 꺼져 있거나 리눅스 컨테이너를 쓸 수 없습니다. $weak")
                    [Console]::Error.WriteLine('  yes 입력: Docker 없이 점검합니다. 이 PC에 기억해 다음부터 묻지 않습니다(화면 위 알림에서 취소 가능).')
                    [Console]::Error.WriteLine('  그냥 Enter: 켜기만 하고 점검은 막아 둡니다. 화면 위 알림에서 나중에 확인할 수 있습니다.')
                    [Console]::Error.WriteLine('  컨테이너로 격리하려면 Ctrl+C로 끄고 Docker Desktop을 켠 뒤 다시 시작하세요 (설치: winget install Docker.DockerDesktop).')
                    $answer = Read-Host '약한 격리로 점검할까요? (yes / Enter)'
                    # 점검하는 앱을 격리 없이 이 PC에서 돌리게 하는 유일한 동의라, 정확히 yes만 받는다(대소문자는 가리지 않음).
                    if ("$answer".Trim() -ieq 'yes') {
                        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $consent) | Out-Null
                        $stamp = [DateTime]::UtcNow.ToString('yyyy-MM-ddTHH:mm:ssZ')
                        [System.IO.File]::WriteAllText($consent, "{`"confirmedAt`":`"$stamp`",`"via`":`"terminal`"}`n", (New-Object System.Text.UTF8Encoding($false)))
                    } else {
                        [Console]::Error.WriteLine('약한 격리를 확인하지 않았습니다. MergeGuard는 켜지만 점검은 막아 둡니다. Docker를 켜고 다시 시작하거나 화면 위의 알림에서 확인하면 점검할 수 있습니다.')
                    }
                }
                $rest += '--mergeguard.isolation=confirm'
            } else {
                # 터미널이 아닌 곳(스크립트, CI, 서비스)에서는 묻지 못하므로 약한 격리로 바꾸지 않는다. 전에 한 확인도 쓰지 않는다.
                [Console]::Error.WriteLine('Docker가 꺼져 있거나 리눅스 컨테이너를 쓸 수 없습니다. 터미널에서 직접 켠 것이 아니어서 약한 격리로 바꾸지 않았습니다. 점검하려면 Docker Desktop을 리눅스 컨테이너 방식으로 켜세요.')
                [Console]::Error.WriteLine('Docker 없이 점검하려면 옵션을 명시하세요: mergeguard start --mergeguard.isolation=process')
                [Console]::Error.WriteLine($weak)
            }
            [Console]::Error.WriteLine('이 상황의 안내 코드는 START_DOCKER_OFF 입니다. 켜진 뒤 화면의 도움말에서 이 코드로 자세한 설명을 볼 수 있습니다.')
        }
        $url = "http://127.0.0.1:$port"
        [Console]::Error.WriteLine("$url 에서 켭니다. 켜지면 브라우저가 열립니다(열지 않으려면 --no-open). 끄려면 Ctrl+C")
        # 터미널에서 직접 켰을 때만 브라우저를 연다.
        if ($open -and -not [Console]::IsOutputRedirected) {
            Start-Job -ArgumentList $url -ScriptBlock {
                param($u)
                for ($i = 0; $i -lt 90; $i++) {
                    try { Invoke-WebRequest -UseBasicParsing -TimeoutSec 2 -Uri "$u/api/system" | Out-Null; Start-Process $u; break } catch { Start-Sleep -Seconds 1 }
                }
            } | Out-Null
        }
        Invoke-Jar (@('--spring.profiles.active=dist') + $rest)
    }
    '^(init|register|doctor|try|check|draft-rule|export|approve|reject|approve-rule|reject-rule)$' {
        Assert-Java
        Assert-Git
        Invoke-Jar (@($cmd) + $rest)
    }
    '^(help|--help|-h)$' { Show-Usage; exit 0 }
    default { Show-Usage; exit 64 }
}
