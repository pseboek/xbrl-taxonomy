param(
    [Parameter(Mandatory = $true)]
    [string]$TaxonomyRoot,
    [Parameter(Mandatory = $true)]
    [string]$EntryPoint,
    [string]$ArelleVersion = $env:ARELLE_VERSION,
    [string]$ArelleCmd = $env:ARELLE_CMD,
    [string]$LogFile = ""
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($ArelleVersion)) {
    $ArelleVersion = "2.48.1"
}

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
# Compile formula rules without applying filing assertions to an empty instance.
$runLog = "$logPath.$([guid]::NewGuid()).log"
try {
    & $ArelleCmd --packages $taxonomyPath --file $entryPointPath --validate --formula=validate `
        --validationExitCode --captureWarnings --logFile $runLog --logFileMode w `
        --logFormat '[%(levelname)s] %(message)s'
    if (!(Test-Path -LiteralPath $runLog -PathType Leaf)) {
        throw "Arelle did not create a validation log for $entryPointPath."
    }
} finally {
    if (Test-Path -LiteralPath $runLog -PathType Leaf) {
        Move-Item -LiteralPath $runLog -Destination $logPath -Force
    }
}
if ($LASTEXITCODE -ne 0) {
    throw "Taxonomy validation failed. See $logPath."
}

if (!(Select-String -LiteralPath $logPath -Pattern '^\[INFO\] validated in ' -Quiet)) {
    throw "No completed Arelle validation found. See $logPath."
}

Write-Host "Taxonomy validation passed: $entryPointPath"
