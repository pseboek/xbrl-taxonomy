param(
    [Parameter(Mandatory = $true)]
    [string]$TaxonomyRoot,
    [Parameter(Mandatory = $true)]
    [string]$EntryPoint,
    [string]$ArelleVersion = "2.48.1",
    [string]$ArelleCmd = "",
    [string]$LogFile = ""
)

$ErrorActionPreference = "Stop"

$root = (Resolve-Path ".").Path
$taxonomyPath = (Resolve-Path $TaxonomyRoot).Path
$entryPointPath = (Resolve-Path $EntryPoint).Path

if ([string]::IsNullOrWhiteSpace($ArelleCmd)) {
    $bundledArelle = Resolve-Path "./arelle/arelle-win-$ArelleVersion/arelleCmdLine.exe" -ErrorAction SilentlyContinue
    $ArelleCmd = if ($null -ne $bundledArelle) {
        $bundledArelle.Path
    } else {
        "arelleCmdLine"
    }
}

if ([string]::IsNullOrWhiteSpace($LogFile)) {
    $LogFile = Join-Path $root "target/arelle-taxonomy-$ArelleVersion.log"
}
$logPath = [IO.Path]::GetFullPath($LogFile)
New-Item -ItemType Directory -Force (Split-Path $logPath -Parent) | Out-Null

$versionOutput = & $ArelleCmd --version 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "Arelle version check failed for $ArelleCmd."
}
if ($versionOutput -notmatch [regex]::Escape($ArelleVersion)) {
    throw "Expected Arelle $ArelleVersion, but command returned: $versionOutput"
}

Write-Host "Validating $entryPointPath with Arelle $ArelleVersion"
& $ArelleCmd --packages $taxonomyPath --file $entryPointPath --validate --logFile $logPath --logFileMode w
if ($LASTEXITCODE -ne 0) {
    throw "Taxonomy validation failed. See $logPath."
}

$issues = Select-String -Path $logPath -Pattern '\[(error|warning)\]' -CaseSensitive:$false
if ($null -ne $issues) {
    throw "Arelle reported errors or warnings. See $logPath."
}

Write-Host "Taxonomy validation passed: $entryPointPath"
