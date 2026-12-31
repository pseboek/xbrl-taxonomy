#requires -Version 7.3
$ErrorActionPreference = 'Stop'
$temp = [IO.Directory]::CreateTempSubdirectory('esrs-dashboard-').FullName
$previousJobs = $env:QUALITY_JOBS
try {
    New-Item -ItemType Directory -Path "$temp\scripts", "$temp\output", "$temp\target" | Out-Null
    Copy-Item "$PSScriptRoot\quality-dashboard.ps1" "$temp\scripts"
    $dashboard = "$temp\scripts\quality-dashboard.ps1"
    $page = "$temp\output\quality.html"
    $env:QUALITY_JOBS = $null
    & $dashboard
    $html = Get-Content $page -Raw
    if ($html -notmatch '>Nicht geprüft</td>' -or $html -match '>Bestanden</td>|<article>') {
        throw 'Missing reports must not produce metrics or successful checks.'
    }
    '<coverage lines-covered="3" lines-valid="4" branches-covered="1" branches-valid="2"/>' |
        Set-Content "$temp\target\coverage.xml"
    & $dashboard
    if ((Get-Content $page -Raw) -notmatch '4/6') { throw 'Incorrect combined coverage.' }
    '<coverage lines-covered="5" lines-valid="4" branches-covered="0" branches-valid="2"/>' |
        Set-Content "$temp\target\coverage.xml"
    try {
        & $dashboard
        throw 'Dashboard accepted impossible coverage.'
    } catch {
        if ($_.Exception.Message -notlike 'Invalid ratio*') { throw }
    }
    $env:QUALITY_JOBS = '{"local-fast-path":{"result":"failure"},"offline-views":{"result":"success"}}'
    & $dashboard
    $html = Get-Content $page -Raw
    if ($html -notmatch '>Fehlgeschlagen</td>' -or $html -notmatch '>Bestanden</td>' -or $html -match '<article>') {
        throw 'CI must show both job results without reading local measurements.'
    }
} finally {
    $env:QUALITY_JOBS = $previousJobs
    Remove-Item -LiteralPath $temp -Recurse
}
