#requires -Version 7.0
param([Parameter(Mandatory)][string]$Csv)

$ErrorActionPreference = 'Stop'
$rows = @(Import-Csv -LiteralPath $Csv)
if ($rows.Count -ne 18) { throw "Expected 18 benchmark measurements in $Csv." }
$limits = @{
    sample = @{ ms = 6000; memory = 384MB }
    views  = @{ ms = 45000; memory = 1536MB }
    load   = @{ ms = 10000; memory = 512MB }
}
foreach ($profile in 'set1', 'draft') {
    foreach ($scenario in 'sample', 'views', 'load') {
        $group = @($rows | Where-Object { $_.Profile -eq $profile -and $_.Scenario -eq $scenario })
        if (($group.Run | Sort-Object) -join ',' -ne '1,2,3' -or
            ($scenario -eq 'load' -and ($group.Facts -ne '10000'))) {
            throw "Invalid measurements for $profile/$scenario."
        }
        $times = @($group | ForEach-Object { [long]$_.Milliseconds } | Sort-Object)
        $peaks = @($group | ForEach-Object { [long]$_.PeakWorkingSetBytes } | Sort-Object)
        $limit = $limits[$scenario]
        if ($times[0] -le 0 -or $peaks[0] -le 0 -or $times[1] -gt $limit.ms -or $peaks[1] -gt $limit.memory) {
            throw "$profile/$scenario median: $($times[1]) ms, $($peaks[1]) bytes; limits: $($limit.ms) ms, $($limit.memory) bytes. Measurements must be positive."
        }
        Write-Host "$profile/$scenario median: $($times[1]) ms, $($peaks[1]) bytes"
    }
}
