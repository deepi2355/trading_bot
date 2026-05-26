# NIFTY 50 Brutal Stress Test - standalone runner
# Requires: Java 21+, project compiled (mvn compile)
# Does NOT require MySQL or Redis.
#
# Usage:
#   .\run-stress-test.ps1                        # ₹10,000 capital, 100 trades target
#   .\run-stress-test.ps1 -Capital 500000        # ₹5L capital
#   .\run-stress-test.ps1 -Capital 1000000 -Trades 100 -Seed 42

param(
    [double]$Capital = 10000,
    [int]$Trades     = 100,
    [long]$Seed      = 20260526,
    [double]$NiftyPrice = 24400
)

$ErrorActionPreference = 'Stop'
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$classesDir = Join-Path $scriptDir 'target\classes'

if (-not (Test-Path $classesDir)) {
    Write-Host "target\classes missing. Running mvn compile..." -ForegroundColor Yellow
    Push-Location $scriptDir
    try { & mvn -q compile } finally { Pop-Location }
}

$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java' }

Write-Host "Running stress test with capital=₹$Capital, target=$Trades trades..." -ForegroundColor Cyan
& $java -cp $classesDir com.tradingbot.stresstest.StressTestRunner $Capital $Trades $Seed $NiftyPrice

if ($LASTEXITCODE -eq 0) {
    Write-Host "`nReport: $scriptDir\stress_test_report.md" -ForegroundColor Green
    Write-Host "Trades: $scriptDir\trades.csv" -ForegroundColor Green
    Write-Host "Stress: $scriptDir\scenario_summary.csv" -ForegroundColor Green
}
