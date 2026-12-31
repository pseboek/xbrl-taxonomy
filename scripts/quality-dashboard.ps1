#requires -Version 7.3
param([switch]$CheckReports)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$target = Join-Path $root 'target'
$jobs = [ordered]@{}
$numbers = [ordered]@{}
$context = 'Lokale Messdateien · Ergebnisse können aus unterschiedlichen Läufen stammen'
$java = Join-Path $target 'site\jacoco\jacoco.xml'
$python = Join-Path $target 'coverage.xml'
$pit = Join-Path $target 'pit-reports\mutations.xml'
if ($env:QUALITY_JOBS) {
    $jobs = $env:QUALITY_JOBS | ConvertFrom-Json -AsHashtable
    $context = "GitHub Actions · Lauf $env:GITHUB_RUN_NUMBER · $env:GITHUB_SHA"
    $java = Join-Path $target 'quality-input\esrs-build-status\target\site\jacoco\jacoco.xml'
    $python = Join-Path $target 'quality-input\python-coverage\coverage.xml'
    $pit = Join-Path $target 'quality-input\pit-reports\mutations.xml'
}

function Ratio([int]$covered, [int]$total) {
    if ($total -le 0 -or $covered -lt 0 -or $covered -gt $total) { throw "Invalid ratio $covered/$total" }
    '{0:N2} % · {1}/{2}' -f (100 * $covered / $total), $covered, $total
}

if (Test-Path -LiteralPath $java) {
    $report = ([xml](Get-Content $java -Raw)).report
    foreach ($type in 'LINE', 'BRANCH') {
        $counter = $report.counter | Where-Object type -eq $type
        $numbers["JaCoCo · $type"] = Ratio $counter.covered ([int]$counter.covered + [int]$counter.missed)
    }
}
if (Test-Path -LiteralPath $python) {
    $coverage = ([xml](Get-Content $python -Raw)).coverage
    foreach ($kind in 'lines', 'branches') {
        $covered = $coverage."$kind-covered"
        $valid = $coverage."$kind-valid"
        if ($covered -notmatch '^\d+$' -or $valid -notmatch '^\d+$' -or [int]$covered -gt [int]$valid) {
            throw "Invalid ratio for Python ${kind}: $covered/$valid"
        }
    }
    $numbers['Python · Zeilen und Zweige'] = Ratio `
        ([int]$coverage.'lines-covered' + [int]$coverage.'branches-covered') `
        ([int]$coverage.'lines-valid' + [int]$coverage.'branches-valid')
}
if (Test-Path -LiteralPath $pit) {
    $mutations = @(([xml](Get-Content $pit -Raw)).mutations.mutation)
    $numbers['PIT · Kontext und Fakten'] = Ratio @($mutations | Where-Object detected -eq 'true').Count $mutations.Count
}

$checks = [ordered]@{
    'local-fast-path' = 'Java-Tests und PIT'
    'assurance-tests' = 'Dokumentation und Python-Tests'
    'python-coverage' = 'Python-Coverage'
    'offline-views' = 'Browser, Barrierefreiheit und Bildvergleich'
    'taxonomy-validation' = 'Validierung beider Taxonomien'
    'strict-arelle-gate' = 'Strict Gate, Arelle, Viewer und Exporte'
    'pipeline-benchmark' = 'Laufzeit und Speicher'
}
if ($CheckReports) {
    $checks = [ordered]@{
        'views' = 'Browser und Barrierefreiheit'
        'reports' = 'Berichte, Viewer und Assurance'
        'exports' = 'OIM und Report Packages'
        'roundtrip' = 'Arelle-Roundtrip beider Profile'
    }
    foreach ($key in $checks.Keys) {
        $params = switch ($key) {
            'views' { 'browser_smoke.py' }
            'reports' { 'browser_smoke.py'; '--reports-only' }
            'exports' { 'browser_smoke.py'; '--exports-only' }
            'roundtrip' { 'assurance\check_roundtrip.py' }
        }
        $params = @($params)
        $params[0] = Join-Path $PSScriptRoot $params[0]
        python -B @params
        $jobs[$key] = @{ result = if ($LASTEXITCODE -eq 0) { 'success' } else { 'failure' } }
    }
}

$metrics = foreach ($key in $numbers.Keys) {
    "<article>$key<strong>$($numbers[$key])</strong></article>"
}
$labels = @{success='Bestanden'; failure='Fehlgeschlagen'; cancelled='Abgebrochen'; skipped='Übersprungen'}
$rows = foreach ($key in $checks.Keys) {
    $state = $jobs[$key].result
    $label = if (!$state) { 'Nicht geprüft' } elseif ($labels.ContainsKey($state)) { $labels[$state] }
             else { throw "Unknown job result: $state" }
    "<tr><th scope='row'>$($checks[$key])</th><td class='$state'>$label</td></tr>"
}
$path = Join-Path $root 'output\quality.html'
@"
<!doctype html><html lang="de"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>ESRS · Qualitätsdashboard</title>
<style>
body{font:1rem/1.5 system-ui;color:#183249;background:#f1f5f9;max-width:68rem;margin:auto;padding:4vw}
h1{font-size:clamp(1.4rem,5vw,2.5rem)}p{overflow-wrap:anywhere}section{display:grid;gap:1rem;grid-template-columns:repeat(auto-fit,minmax(min(100%,15rem),1fr))}
article,table{background:white;border-radius:.7rem}article{padding:1rem;border-top:4px solid #08756c}
strong{display:block;font-size:1.2rem}table{width:100%;text-align:left;border-spacing:0}th,td{padding:.8rem;border-bottom:1px solid #ccd8e2;overflow-wrap:anywhere}
td{text-align:right}.success{color:#00634b}.failure{color:#ab1620;font-weight:bold}
</style><main><h1>ESRS · Qualitätsdashboard</h1><p>$([Net.WebUtility]::HtmlEncode($context))</p>
<h2>Verfügbare Messwerte</h2><section>$metrics</section>
<p>Fehlende Messdateien werden nicht als bestandene Prüfungen gewertet.</p>
<h2>Prüfungen</h2><table><tbody>$rows</tbody></table>
<p>Erstellt: $([DateTimeOffset]::Now.ToString('u')) · Kein regulatorischer Konformitätsnachweis.</p></main></html>
"@ | Set-Content -LiteralPath $path -Encoding utf8NoBOM
Write-Host $path
if ($CheckReports -and ($jobs.Values.result -contains 'failure')) { throw 'Report checks failed.' }
