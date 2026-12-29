param(
    [string]$EnvFile = ".env",
    [string]$HealthUrl = "http://localhost:8888/actuator/health",
    [int]$MaxAttempts = 12,
    [int]$DelaySeconds = 10
)

$ErrorActionPreference = "Stop"

# 1. Pre-deploy env guard (checks required keys are present and non-empty without printing values).
$requiredKeys = @("SPRING_DATASOURCE_URL", "SPRING_DATASOURCE_USERNAME", "SPRING_DATASOURCE_PASSWORD", "JWT_SECRET")
if (Test-Path $EnvFile) {
    $lines = Get-Content $EnvFile | Where-Object { $_ -and -not $_.StartsWith("#") }
    $map = @{}
    foreach ($line in $lines) {
        $idx = $line.IndexOf("=")
        if ($idx -gt 0) {
            $map[$line.Substring(0, $idx).Trim()] = $line.Substring($idx + 1).Trim()
        }
    }
    $missing = @()
    foreach ($k in $requiredKeys) {
        if (-not $map.ContainsKey($k) -or [string]::IsNullOrWhiteSpace($map[$k])) {
            $missing += $k
        }
    }
    if ($missing.Count -gt 0) {
        Write-Error ("Missing required env keys in " + $EnvFile + ": " + ($missing -join ", "))
        exit 1
    }
    Write-Host "Env guard OK ($EnvFile)."
} else {
    Write-Warning "Env file '$EnvFile' not found; skipping file check."
}

# 2. Bounded healthcheck retry loop (safe for Flyway migrations on first boot).
for ($i = 1; $i -le $MaxAttempts; $i++) {
    try {
        $res = Invoke-RestMethod -Uri $HealthUrl -TimeoutSec 5
        if ($res.status -eq "UP") {
            Write-Host "Healthcheck UP on attempt $i/$MaxAttempts."
            exit 0
        }
    } catch {
        Write-Host "Healthcheck attempt $i/$MaxAttempts not ready yet..."
    }
    if ($i -lt $MaxAttempts) {
        Start-Sleep -Seconds $DelaySeconds
    }
}

Write-Error "Healthcheck failed after $MaxAttempts attempts: $HealthUrl"
exit 1
