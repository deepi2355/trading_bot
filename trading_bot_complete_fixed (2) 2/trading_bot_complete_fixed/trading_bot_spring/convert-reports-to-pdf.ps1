# Markdown -> PDF using Microsoft Edge headless.
# Works around path-with-spaces issue by staging in a clean temp directory.

$ErrorActionPreference = 'Continue'
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path

$msedge = "C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
if (-not (Test-Path $msedge)) {
    $msedge = "C:\Program Files\Microsoft\Edge\Application\msedge.exe"
}
if (-not (Test-Path $msedge)) { throw "msedge.exe not found" }

# Stage area without spaces (Edge headless mis-parses path args with spaces)
$stage = "$env:TEMP\nifty_pdf_stage"
Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $stage -Force | Out-Null

$reports = @(
    @{ md='FINAL_CONSOLIDATED_REPORT.md';        pdf='FINAL_CONSOLIDATED_REPORT.pdf';        title='Final Consolidated Report' },
    @{ md='INSTITUTIONAL_PERFORMANCE_REPORT.md'; pdf='INSTITUTIONAL_PERFORMANCE_REPORT.pdf'; title='Institutional Performance Report' },
    @{ md='stress_test_report.md';               pdf='stress_test_report.pdf';               title='Brutal Stress Test Report' }
)

$htmlTemplate = @'
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<title>__TITLE__</title>
<script src="https://cdn.jsdelivr.net/npm/marked@9.1.5/marked.min.js"></script>
<style>
  @page { size: A4; margin: 18mm 16mm; }
  body { font-family: 'Segoe UI', system-ui, sans-serif; max-width: 800px; margin: 0 auto; padding: 0; color: #1a1a1a; line-height: 1.55; font-size: 10.5pt; }
  h1 { font-size: 20pt; color: #0a0a0a; border-bottom: 3px solid #d32f2f; padding-bottom: 6px; margin-top: 1.2em; page-break-after: avoid; }
  h2 { font-size: 15pt; color: #0a0a0a; border-bottom: 1px solid #ccc; padding-bottom: 3px; margin-top: 1.3em; page-break-after: avoid; }
  h3 { font-size: 12pt; color: #333; margin-top: 1em; page-break-after: avoid; }
  h4 { font-size: 11pt; color: #555; margin-top: 0.9em; }
  p, li { margin: 0.45em 0; }
  table { border-collapse: collapse; margin: 0.7em 0; width: 100%; font-size: 9pt; page-break-inside: avoid; }
  th, td { border: 1px solid #ccc; padding: 4px 7px; text-align: left; vertical-align: top; }
  th { background: #eef2f6; font-weight: 600; }
  tr:nth-child(even) td { background: #fafbfc; }
  code { background: #f4f4f4; padding: 1px 5px; border-radius: 3px; font-size: 0.85em; font-family: 'Consolas', monospace; }
  pre { background: #f4f4f4; padding: 10px; border-radius: 5px; overflow-x: auto; font-size: 8.5pt; page-break-inside: avoid; }
  pre code { background: none; padding: 0; }
  blockquote { border-left: 4px solid #f59e0b; background: #fffbeb; padding: 6px 14px; margin: 0.8em 0; color: #78350f; }
  strong { color: #000; }
  hr { border: none; border-top: 1px solid #ddd; margin: 1.3em 0; }
  a { color: #1d4ed8; text-decoration: none; }
  .banner { background: linear-gradient(135deg, #1e293b 0%, #475569 100%); color: white; padding: 10px 18px; margin-bottom: 18px; border-radius: 4px; font-size: 9pt; }
</style>
</head>
<body>
<div class="banner"><strong>NIFTY 50 Trading System Audit</strong> &middot; Generated 2026-05-26</div>
<div id="content">Loading...</div>
<script id="md" type="text/plain">__MARKDOWN__</script>
<script>
  const raw = document.getElementById('md').textContent;
  document.getElementById('content').innerHTML = marked.parse(raw);
</script>
</body>
</html>
'@

$i = 0
foreach ($r in $reports) {
    $i++
    $mdPath = Join-Path $scriptDir $r.md
    if (-not (Test-Path $mdPath)) {
        Write-Warning "Missing: $($r.md) - skipping"
        continue
    }

    $stageName = "report_$i"
    $htmlPath = Join-Path $stage "$stageName.html"
    $pdfStage = Join-Path $stage "$stageName.pdf"

    Write-Host "Converting: $($r.md) -> $($r.pdf)" -ForegroundColor Cyan

    $md = [IO.File]::ReadAllText($mdPath, [Text.Encoding]::UTF8)
    $mdEscaped = $md.Replace('</script>', '<\/script>')
    $html = $htmlTemplate.Replace('__TITLE__', $r.title).Replace('__MARKDOWN__', $mdEscaped)
    $utf8NoBom = New-Object System.Text.UTF8Encoding $false
    [IO.File]::WriteAllText($htmlPath, $html, $utf8NoBom)

    # Use OLD --headless and clean paths (no spaces)
    $argLine = "--headless --disable-gpu --no-pdf-header-footer --virtual-time-budget=15000 --log-level=3 --print-to-pdf=`"$pdfStage`" `"file:///$($htmlPath -replace '\\','/')`""
    $proc = Start-Process -FilePath $msedge -ArgumentList $argLine -Wait -WindowStyle Hidden -PassThru -RedirectStandardError "$stage\err.log"

    if (Test-Path $pdfStage) {
        $finalPdf = Join-Path $scriptDir $r.pdf
        Copy-Item $pdfStage $finalPdf -Force
        $sizeKB = [math]::Round((Get-Item $finalPdf).Length / 1KB, 1)
        Write-Host "  OK -> $($r.pdf) ($sizeKB KB)" -ForegroundColor Green
    } else {
        Write-Host "  FAILED (exit=$($proc.ExitCode))" -ForegroundColor Red
        Get-Content "$stage\err.log" -ErrorAction SilentlyContinue | Select-Object -First 5 | ForEach-Object { Write-Host "    $_" -ForegroundColor DarkGray }
    }
}

Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue

Write-Host ""
Write-Host "PDFs available in: $scriptDir" -ForegroundColor Yellow
Get-ChildItem -Path $scriptDir -Filter '*.pdf' | Select-Object Name, @{n='Size KB';e={[math]::Round($_.Length/1KB,1)}}, LastWriteTime | Format-Table -AutoSize