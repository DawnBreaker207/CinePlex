param(
    [string]$BaseUrl = 'http://127.0.0.1:8888/api/v1',
    [string]$RedisContainer = 'redis'
)

$ErrorActionPreference = 'Stop'

function Get-StatusCode([string]$Method, [string]$Uri, [hashtable]$Headers = @{}, [string]$Body = $null) {
    try {
        $params = @{ Method = $Method; Uri = $Uri; Headers = $Headers; TimeoutSec = 10; UseBasicParsing = $true }
        if ($Body) { $params.Body = $Body; $params.ContentType = 'application/json' }
        return [int](Invoke-WebRequest @params).StatusCode
    } catch {
        if ($_.Exception.Response) { return [int]$_.Exception.Response.StatusCode }
        throw
    }
}

Write-Host "[1/4] Baseline read check..."
$readBefore = Get-StatusCode -Method GET -Uri "$BaseUrl/movie?page=0&size=5"
if ($readBefore -ne 200) { throw "Baseline read failed: $readBefore" }

Write-Host "[2/4] Stopping Redis container '$RedisContainer'..."
docker stop $RedisContainer | Out-Null
try {
    Start-Sleep -Seconds 2
    $readWhileDown = Get-StatusCode -Method GET -Uri "$BaseUrl/movie?page=0&size=5"
    $payWhileDown = Get-StatusCode -Method POST -Uri "$BaseUrl/payment/create" -Body '{"reservationId":"CHAOS-1","amount":100000,"paymentType":"VNPAY"}'
    Write-Host "   Read while Redis down: $readWhileDown (expected 200)"
    Write-Host "   Payment while Redis down: $payWhileDown (expected 503 fail-closed)"
    if ($readWhileDown -ne 200) { throw "Read path should stay 200!" }
    if ($payWhileDown -ne 503) { throw "Payment path must fail closed with 503!" }
} finally {
    Write-Host "[3/4] Starting Redis container '$RedisContainer'..."
    docker start $RedisContainer | Out-Null
    Start-Sleep -Seconds 3
}

Write-Host "[4/4] Verifying recovery..."
$readAfter = Get-StatusCode -Method GET -Uri "$BaseUrl/movie?page=0&size=5"
Write-Host "   Read after recovery: $readAfter"
if ($readAfter -ne 200) { throw "Recovery read failed: $readAfter" }
Write-Host "Chaos Redis test PASSED."
