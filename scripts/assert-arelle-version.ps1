param(
    [Parameter(Mandatory)][string]$Command,
    [Parameter(Mandatory)][string]$Expected
)

$ErrorActionPreference = 'Stop'
$lines = & $Command --version 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "Arelle version check failed for ${Command}: $lines"
}
$versions = @($lines | ForEach-Object {
    if ("$_" -match '^\s*Arelle(?:\(r\))?\s+(\S+)') { $Matches[1] }
})
if ($versions.Count -ne 1 -or $versions[0] -cne $Expected) {
    throw "Expected Arelle $Expected, but command returned: $lines"
}
