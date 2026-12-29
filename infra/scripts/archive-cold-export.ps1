param(
    [Parameter(Mandatory = $false)]
    [ValidatePattern('^\d{4}-\d{2}$')]
    [string]$YearMonth = (Get-Date).AddMonths(-1).ToString("yyyy-MM"),

    [string]$OutputDir = "D:\Code\CinePlex\infra\archive-out",
    [string]$MysqlContainer = "mysql",
    [string]$Database = "booking_ticket",
    [string]$S3Endpoint = "",
    [string]$S3Bucket = "",
    [switch]$VerifyOnly
)

$ErrorActionPreference = "Stop"

$bundleDir = Join-Path $OutputDir $YearMonth
$shaFile = Join-Path $bundleDir "manifest.sha256"
$metaFile = Join-Path $bundleDir "manifest.json"

if ($VerifyOnly) {
    if (-not (Test-Path $shaFile)) {
        throw "Missing checksum manifest: $shaFile"
    }
    $lines = Get-Content $shaFile | Where-Object { $_ -and $_.Trim() -ne "" }
    foreach ($line in $lines) {
        $parts = $line -split '\s+', 2
        if ($parts.Count -ne 2) { throw "Malformed sha256 line: $line" }
        $expected = $parts[0].Trim().ToLowerInvariant()
        $filePath = Join-Path $bundleDir $parts[1].Trim()
        if (-not (Test-Path $filePath)) { throw "Missing archive file: $filePath" }
        $actual = (Get-FileHash -Path $filePath -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($actual -ne $expected) {
            throw "SHA-256 mismatch for $($parts[1]): expected=$expected actual=$actual"
        }
        Write-Host "[OK] Verified $($parts[1]) ($actual)" -ForegroundColor Green
    }
    Write-Host "=== PASS: Archive bundle $YearMonth verified ===" -ForegroundColor Green
    exit 0
}

# Read DB password silently from env or backend/dawn-web/.env (never print)
$dbPassword = $env:SPRING_DATASOURCE_PASSWORD
if (-not $dbPassword) {
    $envPath = "D:\Code\CinePlex\backend\dawn-web\.env"
    if (Test-Path $envPath) {
        $line = Get-Content $envPath | Where-Object { $_ -match '^SPRING_DATASOURCE_PASSWORD=' } | Select-Object -First 1
        if ($line) { $dbPassword = $line -replace '^SPRING_DATASOURCE_PASSWORD=', '' }
    }
}
if (-not $dbPassword) {
    throw "SPRING_DATASOURCE_PASSWORD is not set in environment or backend/dawn-web/.env"
}

$startDate = "$YearMonth-01 00:00:00"
$nextMonth = ([datetime]::ParseExact("$YearMonth-01", "yyyy-MM-dd", $null)).AddMonths(1).ToString("yyyy-MM-dd 00:00:00")

New-Item -ItemType Directory -Path $bundleDir -Force | Out-Null

function Export-GzipQuery {
    param([string]$Sql, [string]$OutFile)
    $raw = $Sql | docker exec -i -e MYSQL_PWD="$dbPassword" $MysqlContainer mysql -uroot --batch --raw $Database 2>$null
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL export query failed for $OutFile"
    }
    $fs = [System.IO.File]::Create($OutFile)
    try {
        $gz = New-Object System.IO.Compression.GzipStream($fs, [System.IO.Compression.CompressionLevel]::Optimal)
        try {
            $writer = New-Object System.IO.StreamWriter($gz, [System.Text.UTF8Encoding]::new($false))
            try {
                foreach ($line in $raw) { $writer.WriteLine($line) }
            } finally { $writer.Dispose() }
        } finally { $gz.Dispose() }
    } finally { $fs.Dispose() }
}

$auditFile = Join-Path $bundleDir "audit_log_$YearMonth.tsv.gz"
$ordersFile = Join-Path $bundleDir "financial_orders_$YearMonth.tsv.gz"

Write-Host "Exporting $YearMonth from $Database to $bundleDir ..." -ForegroundColor Cyan

Export-GzipQuery -OutFile $auditFile -Sql @"
SELECT id, action, entity, entity_id, actor_id, from_state, to_state, status, ip_address, prev_hash, entry_hash, created_at, metadata
FROM audit_log
WHERE created_at >= '$startDate' AND created_at < '$nextMonth'
ORDER BY id ASC;
"@

Export-GzipQuery -OutFile $ordersFile -Sql @"
SELECT
  r.id AS reservation_id, r.reservation_code, r.user_id, r.channel, r.status,
  r.total_amount, r.combo_amount, r.discount_amount, r.created_at,
  t.name AS theater_name, rm.name AS room_name, m.title AS movie_title,
  s.show_date, s.show_time,
  tk.id AS ticket_id, tk.seat_label, tk.ticket_type, tk.price AS ticket_price,
  p.txn_ref, p.method AS pay_method, p.status AS pay_status, p.amount AS pay_amount, p.paid_at
FROM reservation r
JOIN showtime s ON s.id = r.showtime_id
JOIN room rm ON rm.id = s.room_id
JOIN theater t ON t.id = rm.theater_id
JOIN movie m ON m.id = s.movie_id
LEFT JOIN ticket tk ON tk.reservation_id = r.id
LEFT JOIN payment p ON p.reservation_code = r.reservation_code AND p.status = 'PAID'
WHERE r.status IN ('CONFIRMED', 'REFUNDED')
  AND r.created_at >= '$startDate' AND r.created_at < '$nextMonth'
ORDER BY r.id ASC, tk.id ASC;
"@

$chainMetaSql = @"
SELECT COUNT(*), COALESCE(MIN(id), 0), COALESCE(MAX(id), 0),
       COALESCE((SELECT entry_hash FROM audit_log WHERE created_at >= '$startDate' AND created_at < '$nextMonth' AND entry_hash IS NOT NULL ORDER BY id DESC LIMIT 1), '')
FROM audit_log
WHERE created_at >= '$startDate' AND created_at < '$nextMonth';
"@
$chainLine = ($chainMetaSql | docker exec -i -e MYSQL_PWD="$dbPassword" $MysqlContainer mysql -uroot --batch --skip-column-names $Database 2>$null) | Select-Object -First 1
$cParts = ($chainLine -split '\t')

$shaLines = @()
foreach ($f in @($auditFile, $ordersFile)) {
    $name = [System.IO.Path]::GetFileName($f)
    $hash = (Get-FileHash -Path $f -Algorithm SHA256).Hash.ToLowerInvariant()
    $shaLines += "$hash  $name"
}
$shaLines | Set-Content -Path $shaFile -Encoding UTF8

$manifestObj = [ordered]@{
    yearMonth = $YearMonth
    exportedAtUtc = (Get-Date).ToUniversalTime().ToString("o")
    auditRowCount = [long]($cParts[0])
    auditMinId = [long]($cParts[1])
    auditMaxId = [long]($cParts[2])
    auditHeadEntryHash = if ($cParts.Count -ge 4) { $cParts[3] } else { "" }
    files = @([System.IO.Path]::GetFileName($auditFile), [System.IO.Path]::GetFileName($ordersFile))
}
$manifestObj | ConvertTo-Json -Depth 4 | Set-Content -Path $metaFile -Encoding UTF8

Write-Host "[OK] Exported & hashed $YearMonth -> $bundleDir" -ForegroundColor Green

if ($S3Endpoint -and $S3Bucket) {
    Write-Host "Uploading bundle to s3://$S3Bucket/archive/$YearMonth/ via $S3Endpoint ..." -ForegroundColor Cyan
    aws --endpoint-url $S3Endpoint s3 cp $bundleDir "s3://$S3Bucket/archive/$YearMonth/" --recursive
    if ($LASTEXITCODE -ne 0) { throw "S3 upload failed" }
    Write-Host "[OK] Uploaded to S3/SeaweedFS" -ForegroundColor Green
}
