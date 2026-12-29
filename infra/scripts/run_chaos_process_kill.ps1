param(
  [string]$JarPath = "D:\Code\CinePlex\backend\dawn-web\target\dawn-web-0.0.1-SNAPSHOT.jar",
  [int]$Port = 8899,
  [string]$Profile = "local"
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $JarPath)) {
  Write-Error "JAR not found: $JarPath. Build first with mvnw install -DskipTests -pl dawn-web -am"
  exit 1
}

function Wait-ForHealth {
  param([string]$Url, [int]$TimeoutSeconds = 90)
  $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
  while ((Get-Date) -lt $deadline) {
    try {
      $resp = Invoke-RestMethod -Uri $Url -TimeoutSec 2
      if ($resp.status -eq "UP") { return $true }
    } catch { }
    Start-Sleep -Seconds 2
  }
  return $false
}

$healthUrl = "http://127.0.0.1:$Port/api/v1/actuator/health"
$proc = $null

try {
  Write-Host "[1/4] Starting isolated CinePlex instance on :$Port..." -ForegroundColor Cyan
  $proc = Start-Process -FilePath "java" -ArgumentList @("-jar", $JarPath, "--spring.profiles.active=$Profile", "--server.port=$Port") -PassThru -WindowStyle Hidden
  if (-not (Wait-ForHealth -Url $healthUrl)) {
    throw "Instance failed to become healthy on :$Port"
  }

  Write-Host "[2/4] Probing public catalog & JWKS before kill..." -ForegroundColor Cyan
  $jwks = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/.well-known/jwks.json" -TimeoutSec 5
  if (-not $jwks.keys -or $jwks.keys.Count -lt 1) {
    throw "JWKS endpoint returned no keys before kill"
  }

  Write-Host "[3/4] Hard-killing process PID $($proc.Id) (simulates SIGKILL)..." -ForegroundColor Yellow
  Stop-Process -Id $proc.Id -Force
  Start-Sleep -Seconds 3

  Write-Host "[4/4] Restarting CinePlex on :$Port and verifying recovery..." -ForegroundColor Cyan
  $proc = Start-Process -FilePath "java" -ArgumentList @("-jar", $JarPath, "--spring.profiles.active=$Profile", "--server.port=$Port") -PassThru -WindowStyle Hidden
  if (-not (Wait-ForHealth -Url $healthUrl)) {
    throw "Instance failed to recover cleanly after hard kill"
  }

  $jwksAfter = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/.well-known/jwks.json" -TimeoutSec 5
  if (-not $jwksAfter.keys -or $jwksAfter.keys.Count -lt 1) {
    throw "JWKS endpoint missing keys after recovery"
  }

  Write-Host "PASS: Out-of-process hard kill & restart recovery verified cleanly." -ForegroundColor Green
} finally {
  if ($proc -and -not $proc.HasExited) {
    Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
  }
}
