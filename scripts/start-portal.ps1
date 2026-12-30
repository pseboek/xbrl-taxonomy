#requires -Version 7.3
param([switch]$PortalOnly, [switch]$NoOpen)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
Push-Location (Split-Path $PSScriptRoot)
$oldPath = $env:PATH
$oldProfile = $env:PIPELINE_PROFILE
$oldSkip = $env:SKIP_TAXONOMY_VISUALIZATION
try {
    if (Test-Path .\.venv\Scripts\python.exe) {
        $env:PATH = "$PWD\.venv\Scripts;$env:PATH"
    }
    if (!$PortalOnly) {
        $env:SKIP_TAXONOMY_VISUALIZATION = 'true'
        foreach ($env:PIPELINE_PROFILE in 'set1', 'draft') {
            pwsh -NoProfile -File .\scripts\run-strict-production-gate.ps1 -ArelleCmd arelleCmdLine
        }
        python -B scripts\reference_network.py
        python -B scripts\esrs_views.py
        python -B scripts\assurance\run.py --date 2026-08-30 --inputs scripts\assurance\synthetic.json
        python -B scripts\assurance\run.py
        python -B scripts\assurance\export_oim.py output\2023-12-22\report-instance.xml output\2026-08-30\report-instance.xml
        foreach ($date in '2023-12-22', '2026-08-30') {
            python -B scripts\report_package.py --date $date
        }
        $env:SKIP_TAXONOMY_VISUALIZATION = 'false'
        mvn -q exec:java "-Dexec.args=visualizations mapping\map-esrs-2023-12-22.json mapping\report-layout-map.json 'specifications\ESRS Set 1 XBRL Taxonomy' output\2023-12-22\taxonomy-visualization.html"
        mvn -q exec:java '-Dexec.args=visualizations mapping\map-esrs-2026-08-30.json mapping\report-layout-map.json specifications\Revised-ESRS-Draft-XBRL-Taxonomy-September-2026 output\2026-08-30\taxonomy-visualization.html'
    }
    python -B scripts\start_portal.py
    if (!$NoOpen) { Start-Process .\output\index.html }
} finally {
    $env:PATH = $oldPath
    $env:PIPELINE_PROFILE = $oldProfile
    $env:SKIP_TAXONOMY_VISUALIZATION = $oldSkip
    Pop-Location
}
