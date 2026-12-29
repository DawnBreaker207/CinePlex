param(
    [string]$JarPath = "D:\Code\CinePlex\backend\dawn-web\target\dawn-web-0.0.1-SNAPSHOT.jar",
    [string]$BaseUrl = "http://127.0.0.1:8888",
    [int]$BootTimeoutSeconds = 45
)

$ErrorActionPreference = "Stop"

# Out-of-process resilience drill (inspired by Go/backend/internal/chaostest/chaos_test.go):
# 1. Verifies live health endpoint responds 200 UP
# 2. Hard-kills the running JVM process
# 3. Reboots the real JAR as an independent OS process
# 4. Confirms Flyway validation, health recovery, and consistent read API state after crash.

function Wait-ForHealth {
    param([string]$Url, [int]$TimeoutSec)
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        try {
            $res = Invoke-RestMethod -Uri "$Url/actuator/health" -TimeoutSec 3
            if ($res.status -eq "UP") { return $true }
        } catch { }
        Start-Sleep -Seconds 2
    }
    return $false
}

Write-Host "[1/4] Checking initial health at $BaseUrl..."
if (-not (Wait-ForHealth -Url $BaseUrl -TimeoutSec 10)) {
    throw "Backend is not running/healthy at $BaseUrl before drill."
}

Write-Host "[2/4] Finding & hard-killing JVM hosting dawn-web..."
$proc = Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -like "*dawn-web*" } | Select-Object -First 1
if (-not $proc) {
    throw "Could not locate running dawn-web java process."
}
Stop-Process -Id $proc.ProcessId -Force
Write-Host "Killed PID $($proc.ProcessId). Waiting 2s..."
Start-Sleep -Seconds 2

Write-Host "[3/4] Rebooting $JarPath..."
$jarDir = Split-Path -Parent (Split-Path -Parent $JarPath)
$newProc = Start-Process -FilePath "java" `
    -ArgumentList "-jar `"$JarPath`" --spring.profiles.active=local --dawn.app.payment.mock-enabled=true" `
    -WorkingDirectory $jarDir `
    -PassThru

if (-not (Wait-ForHealth -Url $BaseUrl -TimeoutSec $BootTimeoutSeconds)) {
    throw "Backend failed to recover within ${BootTimeoutSeconds}s after hard kill!"
}

Write-Host "[4/4] Verifying core API integrity post-crash..."
$summary = Invoke-RestMethod -Uri "$BaseUrl/api/v1/showtime/1/summary" -TimeoutSec 5
if (-not $summary.data.showtime.id) {
    throw "Post-crash summary check failed!"
}

Write-Host "PASS: Chaos restart drill succeeded (new PID $($newProc.Id))."
