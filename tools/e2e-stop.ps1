# 돌던 점검의 취소와 점검 도중의 mergeguard stop을 설치본으로 끝까지 돌려 본다(CI의 windows). PowerShell 7로 돌린다.
#   tools/e2e-stop.ps1 -Repo <stockroom 저장소> -Work <새 작업 폴더> -JavaHome <JDK 21 폴더> [-Port 18074]
# PATH의 mergeguard를 부른다. 점검은 약한 격리(process)로 돈다. 맥과 리눅스에서도 돈다.
param([Parameter(Mandatory)][string]$Repo, [Parameter(Mandatory)][string]$Work, [Parameter(Mandatory)][string]$JavaHome, [int]$Port = 18074)
$ErrorActionPreference = 'Stop'
$env:MERGEGUARD_HOME = $Work
$env:MERGEGUARD_URL = "http://127.0.0.1:$Port"
$Url = $env:MERGEGUARD_URL
$Src = Join-Path $PSScriptRoot '../lab/stockroom-src/mergeguard'
$Temp = [System.IO.Path]::GetTempPath()

function Start-MergeGuard {
    $job = Start-Job -ArgumentList $Port -ScriptBlock { param($p) mergeguard start "--server.port=$p" --no-open --mergeguard.isolation=process 2>&1 }
    foreach ($i in 1..90) {
        try { Invoke-RestMethod -TimeoutSec 2 -Uri "$Url/api/system" | Out-Null; return $job } catch { Start-Sleep -Seconds 1 }
    }
    Receive-Job $job | Write-Host
    throw '서버가 켜지지 않았습니다'
}

# 점검을 시작하고, 앱을 띄우는 단계까지 간 순간의 기록을 돌려준다.
function Start-Check {
    $job = Start-Job { mergeguard check stockroom feature/cancel-order feature/deferred-stock 2>&1 }
    foreach ($i in 1..600) {
        $r = @(Invoke-RestMethod -Uri "$Url/api/runs?limit=1") | Select-Object -First 1
        if ($r -and $r.status -eq 'running') {
            $d = Invoke-RestMethod -Uri "$Url/api/runs/$($r.runId)"
            if ($d.progressStage -and ($d.progressStage.PSObject.Properties.Value -contains 'run')) {
                $dir = Get-ChildItem -LiteralPath (Join-Path $Work "data/runs/$($r.runId)/runner") -Directory | Select-Object -First 1
                return @{ job = $job; id = $r.runId; runner = $dir.Name }
            }
        }
        Start-Sleep -Milliseconds 300
    }
    Receive-Job $job | Write-Host
    throw '점검이 앱을 띄우는 단계까지 가지 않았습니다'
}

function Assert-Nothing([string]$runner) {
    $dirs = @(Get-ChildItem -LiteralPath $Temp -Directory -Filter "mergeguard-$runner-*")
    if ($dirs.Count) { throw "임시 폴더가 남았습니다: $($dirs.FullName -join ', ')" }
    $procs = @(Get-Process -Name java -ErrorAction SilentlyContinue | Where-Object { $_.CommandLine -match [regex]::Escape($runner) -or $_.CommandLine -match 'mergeguard\.runner\.Main' })
    if ($procs.Count) { throw "프로세스가 남았습니다: $($procs.CommandLine -join "`n")" }
}

$server = Start-MergeGuard
try {
    mergeguard register stockroom $Repo --adapter (Join-Path $Src 'adapter.json') | Out-Null
    mergeguard draft-rule stockroom (Join-Path $Src 'rules.json') | Out-Null
    $token = (Get-Content -Raw (Join-Path $Work 'data/approval-token')).Trim()
    $body = '{"decision":"adopted","by":"rules.json in the repository (e2e-stop)","via":"terminal","note":"applied as-is"}'
    foreach ($r in @(Get-Content -Raw -Encoding UTF8 (Join-Path $Src 'rules.json') | ConvertFrom-Json)) {
        Invoke-RestMethod -Method Post -ContentType 'application/json' -Headers @{ 'X-MergeGuard-Approval' = $token } -Body $body -Uri "$Url/api/projects/stockroom/rules/$($r.rule.id)/decision" | Out-Null
    }

    $c = Start-Check
    Invoke-RestMethod -Method Post -ContentType 'application/json' -Body '{}' -Headers @{ Origin = $Url } -Uri "$Url/api/runs/$($c.id)/cancel" | Out-Null
    foreach ($i in 1..60) { $d = Invoke-RestMethod -Uri "$Url/api/runs/$($c.id)"; if ($d.status -ne 'running') { break }; Start-Sleep -Milliseconds 500 }
    if ($d.status -ne 'failed' -or $d.error.code -ne 'RUN_CANCELLED') { throw "취소한 점검의 기록이 다릅니다: $($d.status) $($d.error | ConvertTo-Json -Compress)" }
    if ($d.error.message -match '남아 있을 수') { throw "취소한 점검을 다 치우지 못했습니다: $($d.error.message)" }
    Assert-Nothing $c.runner
    Write-Host '점검 취소: 통과'

    $c = Start-Check
    $out = (mergeguard stop | Out-String)
    if ($LASTEXITCODE -ne 0 -or $out -match '강제로') { throw "stop이 서버를 스스로 끄게 하지 못했습니다($LASTEXITCODE): $out" }
    $j = Get-Content -Raw -Encoding UTF8 (Join-Path $Work "data/runs/$($c.id)/job.json") | ConvertFrom-Json
    if ($j.error.code -ne 'SERVER_STOPPED') { throw "끈 까닭이 다릅니다: $($j.error | ConvertTo-Json -Compress)" }
    if (Test-Path (Join-Path $Work "data/runs/$($c.id)/leftover.json")) { throw "뒷정리를 끝내지 못했습니다: $($j.error.message)" }
    Assert-Nothing $c.runner
    Write-Host '점검 도중의 mergeguard stop: 통과'

    # 서버가 갑자기 죽은 뒤 그 번호를 다른 Java 프로그램이 받은 것처럼 적어 둔다.
    $sleep = Join-Path $Work 'Sleep.java'
    'public class Sleep { public static void main(String[] a) throws Exception { Thread.sleep(120000); } }' | Out-File -FilePath $sleep -Encoding ascii
    $other = Start-Process -PassThru -FilePath (Join-Path $JavaHome 'bin/java') -ArgumentList "`"$sleep`""
    try {
        Start-Sleep -Seconds 2
        "{`"pid`":$($other.Id),`"port`":$Port,`"url`":`"$Url`",`"version`":`"x`"}" | Out-File -FilePath (Join-Path $Work 'data/server.json') -Encoding ascii
        $out = (mergeguard stop | Out-String)
        if ($other.HasExited) { throw "다른 Java 프로그램을 껐습니다: $out" }
        if ($out -notmatch '켜져 있는 MergeGuard가 없습니다') { throw "다른 프로그램을 MergeGuard로 보았습니다: $out" }
    } finally { Stop-Process -Id $other.Id -Force -ErrorAction SilentlyContinue }
    Write-Host '다른 Java 프로그램은 끄지 않음: 통과'
} catch {
    Write-Host "실패: $($_.Exception.Message)"
    Write-Host $_.ScriptStackTrace
    Receive-Job $server -ErrorAction SilentlyContinue | Select-Object -Last 40 | Write-Host
    Get-ChildItem (Join-Path $Work 'data/runs') -Recurse -Filter runner.log -ErrorAction SilentlyContinue | ForEach-Object { Write-Host "== $($_.FullName)"; Get-Content $_.FullName -Tail 20 -Encoding UTF8 | Write-Host }
    exit 1
}
exit 0
