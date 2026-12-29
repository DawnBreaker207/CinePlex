param(
  [string]$BaseUrl = "http://127.0.0.1:8888",
  [string]$OutDir = "$PSScriptRoot\results",
  [string[]]$Scenarios = @("load-test-seathold", "seat_hold_storm", "sse_fanout_load", "soak_and_race")
)

$ErrorActionPreference = "Stop"
if (-not (Get-Command k6 -ErrorAction SilentlyContinue)) {
  Write-Error "k6 is not installed or not on PATH. Install via: winget install k6"
  exit 1
}

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$scriptsRoot = Split-Path -Parent $PSScriptRoot
$stamp = Get-Date -Format "yyyyMMdd-HHmm"

foreach ($name in $Scenarios) {
  $scriptPath = Join-Path $scriptsRoot "$name.js"
  if (-not (Test-Path $scriptPath)) {
    Write-Warning "Skipping missing scenario: $scriptPath"
    continue
  }
  $rawOut = Join-Path $OutDir "$name-$stamp.json"
  $sumOut = Join-Path $OutDir "$name-$stamp.summary.json"
  Write-Host "=== Running $name against $BaseUrl ===" -ForegroundColor Cyan
  k6 run -e "BASE_URL=$BaseUrl" --out "json=$rawOut" --summary-export "$sumOut" "$scriptPath"
  if ($LASTEXITCODE -ne 0) {
    Write-Warning "Scenario $name exited with code $LASTEXITCODE"
  }
}

if (Get-Command python -ErrorAction SilentlyContinue) {
  python "$PSScriptRoot\summary.py" "$OutDir"
  python "$PSScriptRoot\chart.py" "$OutDir" (Join-Path $OutDir "report-$stamp.html")
} else {
  Write-Warning "Python not found; skipping summary table and HTML chart generation."
}
