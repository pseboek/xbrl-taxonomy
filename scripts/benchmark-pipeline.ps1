#requires -Version 7.0
param(
    [ValidateRange(1, 100000)]
    [int]$Facts = 10000,
    [ValidateRange(1, 20)]
    [int]$Runs = 3,
    [switch]$CheckLimits
)

$ErrorActionPreference = 'Stop'
if ($CheckLimits -and ($Runs -ne 3 -or $Facts -ne 10000)) {
    throw 'Performance checks require -Runs 3 -Facts 10000.'
}
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $root = (Get-Location).Path
    $dir = Join-Path $root "target\benchmarks\$([guid]::NewGuid())"
    New-Item -ItemType Directory -Path $dir | Out-Null
    $deps = Join-Path $dir 'dependencies.txt'
    mvn -B -q compile dependency:build-classpath '-DincludeScope=runtime' "-Dmdep.outputFile=$deps"
    if ($LASTEXITCODE -ne 0) { throw 'Benchmark compilation failed.' }
    $classpath = (Join-Path $root 'target\classes') + [IO.Path]::PathSeparator + (Get-Content $deps -Raw).Trim()
    $csv = Join-Path $dir 'results.csv'
    # The Windows javapath launcher can spawn a separate JVM, hiding its memory use.
    $settings = java -XshowSettings:properties -version 2>&1
    $homeLine = $settings | Select-String '^\s*java\.home = (.+)$'
    if ($LASTEXITCODE -ne 0 -or !$homeLine) { throw 'Cannot locate java.home.' }
    $java = Join-Path $homeLine.Matches[0].Groups[1].Value.Trim() 'bin\java'

    foreach ($profile in 'set1', 'draft') {
        $suffix = if ($profile -eq 'draft') { '-draft' } else { '' }
        $sample = Join-Path $root "src\main\resources\testdata\fictive-esrs-input$suffix.json"
        $report = Get-Content $sample -Raw | ConvertFrom-Json -AsHashtable
        $sampleCount = $report.facts.Count
        $report.facts = @(for ($i = 1; $i -le $Facts; $i++) {
            @{ field = 'company.totalEnergyConsumption'; value = "$i" }
        })
        $load = Join-Path $dir "$profile-load.json"
        $report | ConvertTo-Json -Depth 8 -Compress | Set-Content $load -Encoding utf8NoBOM

        foreach ($scenario in 'sample', 'views', 'load') {
            $synthetic = $scenario -eq 'load'
            $expected = if ($synthetic) { $Facts } else { $sampleCount }
            for ($run = 1; $run -le $Runs; $run++) {
                $out = Join-Path $dir "$profile-$scenario-$run"
                $start = [Diagnostics.ProcessStartInfo]::new($java)
                $start.WorkingDirectory = $root
                $start.UseShellExecute = $false
                foreach ($arg in '-cp', $classpath, 'org.esrs.pipeline.EsrsPipelineApplication') {
                    $start.ArgumentList.Add($arg)
                }
                foreach ($key in @($start.Environment.Keys)) {
                    if ($key -like 'PIPELINE_*') { $start.Environment.Remove($key) | Out-Null }
                }
                $start.Environment['PIPELINE_PROFILE'] = $profile
                $start.Environment['PIPELINE_INPUT_JSON'] = $synthetic ? $load : $sample
                $start.Environment['PIPELINE_OUTPUT_DIR'] = $out
                $start.Environment['SKIP_TAXONOMY_VISUALIZATION'] = ($scenario -ne 'views').ToString()
                $start.Environment['SKIP_ARELLE'] = 'true'
                $start.Environment['REQUIRE_VIEWER_PLUGIN'] = 'false'
                $start.Environment['ENFORCE_MAPPING_SCOPE'] = 'true'

                $peak = 0L
                $clock = [Diagnostics.Stopwatch]::StartNew()
                $process = [Diagnostics.Process]::Start($start)
                try {
                    while (!$process.WaitForExit(50)) {
                        $process.Refresh()
                        $peak = [Math]::Max($peak, $process.PeakWorkingSet64)
                    }
                    $clock.Stop()
                    if ($process.ExitCode -ne 0 -or $peak -le 0) {
                        throw "$out failed: exit=$($process.ExitCode), peak=$peak"
                    }
                } finally {
                    $process.Dispose()
                }

                $xbrl = Get-Item (Join-Path $out 'report-instance.xml')
                $inline = Get-Item (Join-Path $out 'report-ixbrl.xhtml')
                $count = ([xml](Get-Content $xbrl.FullName -Raw)).SelectNodes('//*[@contextRef]').Count
                $tags = ([xml](Get-Content $inline.FullName -Raw)).SelectNodes('//*[@contextRef]').Count
                if ($count -ne $expected -or $tags -lt $expected -or ($synthetic -and $tags -ne 2 * $expected)) {
                    throw "$out expected $expected facts, got $count XBRL and $tags inline."
                }
                if ($scenario -eq 'views' -and !(Test-Path (Join-Path $out 'taxonomy-visualization.html'))) {
                    throw "Missing visualization in $out"
                }
                [pscustomobject]@{
                    Profile = $profile
                    Scenario = $scenario
                    Run = $run
                    Facts = $count
                    InlineTags = $tags
                    Milliseconds = $clock.ElapsedMilliseconds
                    PeakWorkingSetBytes = $peak
                    XbrlBytes = $xbrl.Length
                    InlineBytes = $inline.Length
                } | Export-Csv $csv -Append
            }
        }
    }
    Import-Csv $csv | Format-Table
    Write-Host "Benchmark: $csv"
    if ($CheckLimits) {
        & "$PSScriptRoot\check-benchmark.ps1" -Csv $csv
    }
} finally {
    Pop-Location
}
