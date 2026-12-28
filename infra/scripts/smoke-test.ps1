param(
    [string]$BaseUrl = 'http://127.0.0.1:8888',
    [string]$NginxUrl = 'http://127.0.0.1'
)

$ErrorActionPreference = 'Stop'

Write-Host "1. Checking backend /actuator/health..."
$health = Invoke-RestMethod -Uri "$BaseUrl/actuator/health" -TimeoutSec 10
if ($health.status -ne 'UP') {
    throw "Backend health is $($health.status)"
}
Write-Host "   Health OK: $($health.status)"

Write-Host "2. Checking public movies endpoint..."
$movies = Invoke-WebRequest -Uri "$BaseUrl/api/v1/movie?page=0&size=5" -UseBasicParsing -TimeoutSec 10
if ($movies.StatusCode -ne 200) {
    throw "Expected 200 from /api/v1/movie, got $($movies.StatusCode)"
}
Write-Host "   Public movies OK (200)"

Write-Host "3. Checking Nginx security headers (optional if Nginx is up)..."
try {
    $resp = Invoke-WebRequest -Uri $NginxUrl -Method Head -UseBasicParsing -TimeoutSec 5
    foreach ($h in @('X-Content-Type-Options', 'X-Frame-Options', 'Referrer-Policy', 'Content-Security-Policy')) {
        if (-not $resp.Headers[$h]) {
            Write-Warning "Missing security header: $h"
        } else {
            Write-Host "   Header OK: $h"
        }
    }
} catch {
    Write-Warning "Nginx check skipped (not reachable at $NginxUrl)"
}

Write-Host "Smoke test completed."
