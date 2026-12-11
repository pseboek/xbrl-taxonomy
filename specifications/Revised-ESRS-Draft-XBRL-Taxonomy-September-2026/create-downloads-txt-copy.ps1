[CmdletBinding()]
param(
    [string]$SourceRoot = (Join-Path $PSScriptRoot 'downloads'),
    [string]$TargetRoot = (Join-Path $PSScriptRoot 'downloads-txt')
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 2.0

$source = [IO.Path]::GetFullPath($SourceRoot)
$target = [IO.Path]::GetFullPath($TargetRoot)

if (-not [IO.Directory]::Exists($source)) {
    throw "Source directory not found: $source"
}
if ([IO.Directory]::Exists($target)) {
    Remove-Item -LiteralPath $target -Recurse -Force
}
New-Item -ItemType Directory -Path $target -Force | Out-Null

function Get-FileSha256([string]$Path) {
    $hash = [Security.Cryptography.SHA256]::Create()
    try {
        $stream = [IO.File]::OpenRead($Path)
        try {
            return ([BitConverter]::ToString($hash.ComputeHash($stream))).Replace('-', '').ToLowerInvariant()
        } finally {
            $stream.Dispose()
        }
    } finally {
        $hash.Dispose()
    }
}

$files = @(Get-ChildItem -LiteralPath $source -Recurse -File | Sort-Object FullName)
$inventory = foreach ($file in $files) {
    [pscustomobject]@{
        SourcePath = $file.FullName
        RelativePath = $file.FullName.Substring($source.Length + 1)
        Bytes = $file.Length
        Sha256 = Get-FileSha256 $file.FullName
    }
}

$groups = @($inventory | Group-Object Sha256 | Sort-Object Name)
$keptRows = @()
$removedRows = @()

foreach ($group in $groups) {
    $members = @($group.Group | Sort-Object RelativePath)
    $kept = $members[0]
    $targetRelative = $kept.RelativePath + '.txt'
    $targetPath = Join-Path $target $targetRelative
    $targetParent = Split-Path $targetPath -Parent
    New-Item -ItemType Directory -Path $targetParent -Force | Out-Null
    Copy-Item -LiteralPath $kept.SourcePath -Destination $targetPath -Force

    $keptRows += [pscustomobject]@{
        SourceRelativePath = $kept.RelativePath
        CopiedPath = $targetRelative
        Sha256 = $kept.Sha256
        Bytes = $kept.Bytes
        DuplicateCount = $members.Count
    }

    for ($i = 1; $i -lt $members.Count; $i++) {
        $removedRows += [pscustomobject]@{
            RemovedSourceRelativePath = $members[$i].RelativePath
            KeptSourceRelativePath = $kept.RelativePath
            KeptCopiedPath = $targetRelative
            Sha256 = $members[$i].Sha256
            Bytes = $members[$i].Bytes
        }
    }
}

$keptPath = Join-Path $target 'copied-files.csv.txt'
$duplicatesPath = Join-Path $target 'removed-duplicates.csv.txt'
$summaryPath = Join-Path $target 'deduplication-summary.json.txt'

$keptRows | Sort-Object SourceRelativePath |
    Export-Csv -LiteralPath $keptPath -NoTypeInformation -Encoding UTF8
$removedRows | Sort-Object RemovedSourceRelativePath |
    Export-Csv -LiteralPath $duplicatesPath -NoTypeInformation -Encoding UTF8

$duplicateGroups = @($groups | Where-Object Count -gt 1)
$summary = [ordered]@{
    createdAt = (Get-Date).ToString('o')
    sourceRoot = $source
    targetRoot = $target
    sourceFileCount = $files.Count
    copiedUniqueFileCount = $keptRows.Count
    removedDuplicateFileCount = $removedRows.Count
    duplicateContentGroups = $duplicateGroups.Count
    namingRule = 'Every copied source file keeps its relative path and receives an additional .txt suffix.'
}
$summary | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $summaryPath -Encoding UTF8

Write-Host ("Created {0}: {1} unique files; removed {2} byte-identical duplicates in {3} groups." -f
    $target, $keptRows.Count, $removedRows.Count, $duplicateGroups.Count)
