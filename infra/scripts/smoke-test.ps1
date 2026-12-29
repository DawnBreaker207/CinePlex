param(
    [string]$BaseUrl = 'http://127.0.0.1:8888',
    [string]$FrontendUrl = 'http://127.0.0.1:4200'
)

$ErrorActionPreference = 'Stop'

Write-Host "1. Checking backend /actuator/health..."
$health = Invoke-RestMethod -Uri "$BaseUrl/actuator/health" -TimeoutSec 10
if ($health.status -ne 'UP') {
    throw "Backend health is $($health.status)"
}
Write-Host "   Health OK: $($health.status)"

Write-Host "2. Checking public movies & JWKS endpoints..."
$movies = Invoke-WebRequest -Uri "$BaseUrl/api/v1/movie?page=0&size=5" -UseBasicParsing -TimeoutSec 10
if ($movies.StatusCode -ne 200) {
    throw "Expected 200 from /api/v1/movie, got $($movies.StatusCode)"
}
$jwks = Invoke-WebRequest -Uri "$BaseUrl/.well-known/jwks.json" -UseBasicParsing -TimeoutSec 10
if ($jwks.StatusCode -ne 200) {
    throw "Expected 200 from /.well-known/jwks.json, got $($jwks.StatusCode)"
}
Write-Host "   Public movies & JWKS OK (200)"

Write-Host "3. Checking backend security headers..."
foreach ($h in @('X-Content-Type-Options', 'X-Frame-Options', 'Referrer-Policy', 'Permissions-Policy')) {
    if (-not $jwks.Headers[$h]) {
        Write-Warning "Missing security header: $h"
    } else {
        Write-Host "   Header OK: $h"
    }
}

Write-Host "4. Checking frontend availability (optional)..."
try {
    $fe = Invoke-WebRequest -Uri $FrontendUrl -Method Head -UseBasicParsing -TimeoutSec 5
    Write-Host "   Frontend OK ($($fe.StatusCode)) at $FrontendUrl"
} catch {
    Write-Warning "Frontend not reachable at $FrontendUrl (start ng serve to test UI)"
}

Write-Host "Smoke test completed."
