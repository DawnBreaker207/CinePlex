param(
    [string]$BaseUrl = "http://localhost:8888",
    [string]$RedisContainer = "redis",
    [int]$RecoveryWaitSeconds = 15
)

$ErrorActionPreference = "Stop"

Write-Host "=== CinePlex Chaos Drill: Redis Outage & Recovery ===" -ForegroundColor Cyan

# 1. Baseline check
$basePricing = Invoke-WebRequest -Uri "$BaseUrl/api/v1/pricing" -UseBasicParsing
if ($basePricing.StatusCode -ne 200) {
    throw "Baseline /api/v1/pricing failed: $($basePricing.StatusCode)"
}
Write-Host "[OK] Baseline /pricing -> 200"

# 2. Stop Redis container
Write-Host "[CHAOS] Stopping Redis container '$RedisContainer'..."
docker stop $RedisContainer | Out-Null
Start-Sleep -Seconds 2

try {
    # 3. Verify graceful fail-open on public cached reads (TwoTierCache falls back to DB/L1)
    $degradedPricing = Invoke-WebRequest -Uri "$BaseUrl/api/v1/pricing" -UseBasicParsing -TimeoutSec 10
    if ($degradedPricing.StatusCode -ne 200) {
        throw "Expected /pricing 200 (fail-open fallback) during Redis outage, got $($degradedPricing.StatusCode)"
    }
    Write-Host "[OK] During Redis outage: /pricing -> 200 (TwoTierCache fail-open)"

    $degradedSeats = Invoke-WebRequest -Uri "$BaseUrl/api/v1/seats/showtime/1" -UseBasicParsing -TimeoutSec 10
    if ($degradedSeats.StatusCode -ne 200) {
        throw "Expected /seats/showtime/1 200 during Redis outage, got $($degradedSeats.StatusCode)"
    }
    Write-Host "[OK] During Redis outage: /seats/showtime/1 -> 200 (MySQL fast-path unaffected)"

    # 4. Verify refresh-token endpoint doesn't 500 without cookie
    $refresh = Invoke-WebRequest -Uri "$BaseUrl/api/v1/auth/refresh-token" -Method POST -UseBasicParsing -TimeoutSec 10
    if ($refresh.StatusCode -ne 204) {
        throw "Expected refresh-token 204, got $($refresh.StatusCode)"
    }
    Write-Host "[OK] During Redis outage: POST /auth/refresh-token -> 204"
}
finally {
    # 5. Always restore Redis container
    Write-Host "[RECOVER] Starting Redis container '$RedisContainer'..."
    docker start $RedisContainer | Out-Null
}

# 6. Wait for Redis readiness and verify Pub/Sub listener re-attaches / API healthy
$deadline = (Get-Date).AddSeconds($RecoveryWaitSeconds)
$recovered = $false
while ((Get-Date) -lt $deadline) {
    $pong = (docker exec $RedisContainer redis-cli ping 2>$null)
    if ($pong -eq "PONG") {
        $recovered = $true
        break
    }
    Start-Sleep -Seconds 1
}
if (-not $recovered) {
    throw "Redis did not recover within ${RecoveryWaitSeconds}s"
}

$subDeadline = (Get-Date).AddSeconds($RecoveryWaitSeconds)
$subCount = 0
while ((Get-Date) -lt $subDeadline) {
    $raw = docker exec $RedisContainer redis-cli --raw PUBSUB NUMSUB cineplex:cache:evict 2>$null
    $lines = @($raw | Where-Object { $_ -ne "" })
    if ($lines.Count -ge 2 -and [int]$lines[1] -ge 1) {
        $subCount = [int]$lines[1]
        break
    }
    Start-Sleep -Seconds 1
}
if ($subCount -lt 1) {
    throw "Pub/Sub listener did not re-subscribe to cineplex:cache:evict within ${RecoveryWaitSeconds}s"
}

$postPricing = Invoke-WebRequest -Uri "$BaseUrl/api/v1/pricing" -UseBasicParsing -TimeoutSec 10
if ($postPricing.StatusCode -ne 200) {
    throw "Post-recovery /pricing failed: $($postPricing.StatusCode)"
}
Write-Host "[OK] Post-recovery: /pricing -> 200 | Redis PING=PONG | PUBSUB NUMSUB cineplex:cache:evict -> $subCount"
Write-Host "=== PASS: Redis Chaos Drill Complete ===" -ForegroundColor Green
