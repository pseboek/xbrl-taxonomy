$ErrorActionPreference = 'Stop'
$check = "$PSScriptRoot\assert-arelle-version.ps1"
$cli = Join-Path ([IO.Path]::GetTempPath()) "arelle-$([guid]::NewGuid()).ps1"
try {
    'if ($args[0] -ne "--version") { exit 1 }; "Warning: test"; "Arelle(r) 2.48.1 (64bit)"; exit 0' |
        Set-Content -LiteralPath $cli
    & $check -Command $cli -Expected '2.48.1'
    foreach ($line in 'Arelle(r) 2.48.10 (64bit)', 'Arelle 2.48.1rc1', 'Warning: expected 2.48.1', 'Arelle 2.48.0') {
        "`"$line`"; exit 0" | Set-Content -LiteralPath $cli
        try {
            & $check -Command $cli -Expected '2.48.1'
            throw "Accepted invalid version: $line"
        } catch {
            if ($_.Exception.Message -notlike 'Expected Arelle 2.48.1,*') { throw }
        }
    }
} finally {
    Remove-Item -LiteralPath $cli
}
