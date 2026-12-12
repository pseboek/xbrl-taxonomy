param(
    [string]$ArelleCmd = "",
    [string]$ArelleVersion = "2.48.1"
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($ArelleCmd)) {
    $ArelleCmd = $env:ARELLE_CMD
}
if ([string]::IsNullOrWhiteSpace($ArelleCmd)) {
    $bundledArelle = Resolve-Path "./arelle/arelle-win-$ArelleVersion/arelleCmdLine.exe" -ErrorAction SilentlyContinue
    $ArelleCmd = if ($null -ne $bundledArelle) {
        $bundledArelle.Path
    } else {
        "arelleCmdLine"
    }
}

function Test-ArelleCommand {
    param([string]$Cmd)

    if (Test-Path $Cmd) {
        return $true
    }

    $cmdInfo = Get-Command $Cmd -ErrorAction SilentlyContinue
    return $null -ne $cmdInfo
}

if (-not (Test-ArelleCommand -Cmd $ArelleCmd)) {
    Write-Error "Arelle command not found: $ArelleCmd"
    exit 2
}

$versionOutput = & $ArelleCmd --version 2>&1
if ($LASTEXITCODE -ne 0 -or $versionOutput -notmatch [regex]::Escape($ArelleVersion)) {
    Write-Error "Expected Arelle $ArelleVersion, but command returned: $versionOutput"
    exit 2
}

$env:ARELLE_CMD = $ArelleCmd
$env:ARELLE_VERSION = $ArelleVersion
$env:SKIP_ARELLE = "false"
$env:FAIL_ON_VALIDATION_ISSUES = "true"
$env:REQUIRE_VIEWER_PLUGIN = "true"

if ([string]::IsNullOrWhiteSpace($env:IXBRL_VIEWER_PLUGIN)) {
    $localViewerPlugin = Resolve-Path "./arelle/plugin/iXBRLViewerPlugin/__init__.py" -ErrorAction SilentlyContinue
    if ($null -ne $localViewerPlugin) {
        $env:IXBRL_VIEWER_PLUGIN = $localViewerPlugin.Path
    } else {
        $installedViewerPlugin = & python -c "from pathlib import Path; import iXBRLViewerPlugin; print(Path(iXBRLViewerPlugin.__file__).resolve().parent)" 2>$null
        if ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($installedViewerPlugin)) {
            $env:IXBRL_VIEWER_PLUGIN = $installedViewerPlugin.Trim()
        }
    }
}

Write-Host "Mode: production-grade validation (not the local quick run)"
Write-Host "Arelle command: $ArelleCmd"
Write-Host "Arelle version: $ArelleVersion"

mvn -B verify
if ($LASTEXITCODE -ne 0) {
    Write-Error "Strict production gate failed during Maven verification."
    exit $LASTEXITCODE
}

$env:ARELLE_CMD = $ArelleCmd
$env:SKIP_ARELLE = "false"
$env:FAIL_ON_VALIDATION_ISSUES = "true"
$env:REQUIRE_VIEWER_PLUGIN = "true"

mvn -B exec:java
if ($LASTEXITCODE -ne 0) {
    Write-Error "Strict production gate failed during pipeline execution."
    exit $LASTEXITCODE
}

Write-Host "Strict production gate finished successfully."
