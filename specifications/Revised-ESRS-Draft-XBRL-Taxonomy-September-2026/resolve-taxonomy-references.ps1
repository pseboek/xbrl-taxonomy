[CmdletBinding()]
param(
    [string]$EntryFile = (Join-Path $PSScriptRoot 'xbrl.efrag.org\taxonomy\esrs\2026-08-30\esrs.xsd'),
    [string]$ProjectRoot = $PSScriptRoot,
    [string]$DownloadRoot = (Join-Path $PSScriptRoot 'downloads')
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 2.0

$entryPath = [IO.Path]::GetFullPath($EntryFile)
$projectRootPath = [IO.Path]::GetFullPath($ProjectRoot).TrimEnd('\')
$downloadRootPath = [IO.Path]::GetFullPath($DownloadRoot)

if (-not [IO.File]::Exists($entryPath)) {
    throw "Entry file not found: $entryPath"
}

New-Item -ItemType Directory -Path $downloadRootPath -Force | Out-Null

$queue = New-Object System.Collections.Generic.Queue[object]
$queuedResources = @{}
$processedResources = @{}
$edgesByKey = @{}
$downloadedResources = @{}

function Remove-Fragment([string]$Value) {
    $index = $Value.IndexOf('#')
    if ($index -ge 0) { return $Value.Substring(0, $index) }
    return $Value
}

function Test-WebUri([string]$Value) {
    if ([string]::IsNullOrWhiteSpace($Value)) { return $false }
    $uri = $null
    if (-not [Uri]::TryCreate($Value, [UriKind]::Absolute, [ref]$uri)) { return $false }
    return $uri.Scheme -eq 'http' -or $uri.Scheme -eq 'https'
}

function Get-SafeName([string]$Value) {
    $safe = [Regex]::Replace($Value, '[<>:"/\\|?*]', '_')
    $safe = [Regex]::Replace($safe, '_+', '_').Trim('.', '_')
    if ($safe.Length -eq 0) { return 'index' }
    if ($safe.Length -gt 120) { return $safe.Substring(0, 120) }
    return $safe
}

function Get-LocalDownloadPath([string]$Path) {
    $relative = $Path
    if ($Path.StartsWith($projectRootPath + '\', [StringComparison]::OrdinalIgnoreCase)) {
        $relative = $Path.Substring($projectRootPath.Length + 1)
    } else {
        $relative = Join-Path '_outside-project' (Split-Path $Path -Leaf)
    }
    return Join-Path (Join-Path $downloadRootPath 'local') $relative
}

function Get-WebDownloadPath([Uri]$Uri) {
    $segments = @($Uri.AbsolutePath.Trim('/').Split('/') | Where-Object { $_ -ne '' } | ForEach-Object {
        $decoded = [Uri]::UnescapeDataString($_)
        Get-SafeName $decoded
    })
    if ($segments.Count -eq 0) { $segments = @('index') }
    $leafIndex = $segments.Count - 1
    $leafName = $segments[$leafIndex]
    if ([string]::IsNullOrWhiteSpace([IO.Path]::GetExtension($leafName))) {
        $leafName += '.html'
    }
    if ($Uri.Query) {
        $queryHash = [Security.Cryptography.SHA256]::Create()
        try {
            $bytes = [Text.Encoding]::UTF8.GetBytes($Uri.Query)
            $hash = ([BitConverter]::ToString($queryHash.ComputeHash($bytes))).Replace('-', '').Substring(0, 12)
        } finally {
            $queryHash.Dispose()
        }
        $extension = [IO.Path]::GetExtension($leafName)
        $leafName = [IO.Path]::GetFileNameWithoutExtension($leafName) + '__q_' + $hash + $extension
    }
    $segments[$leafIndex] = $leafName
    $parts = @((Join-Path $downloadRootPath 'web'), (Get-SafeName $Uri.Host), $Uri.Scheme) + $segments
    return [IO.Path]::Combine([string[]]$parts)
}

function Add-Resource([string]$Location, [string]$Origin, [string]$Kind, [string]$RawReference) {
    $locationWithoutFragment = Remove-Fragment $Location
    if ([string]::IsNullOrWhiteSpace($locationWithoutFragment)) { return }

    $resourceKind = if (Test-WebUri $locationWithoutFragment) { 'web' } else { 'local' }
    $canonical = $locationWithoutFragment
    if ($resourceKind -eq 'local') {
        $canonical = [IO.Path]::GetFullPath($locationWithoutFragment)
    } else {
        $uri = [Uri]$locationWithoutFragment
        $canonical = $uri.AbsoluteUri
    }

    $edgeKey = "$Origin`n$RawReference`n$canonical`n$Kind"
    if (-not $edgesByKey.ContainsKey($edgeKey)) {
        $edgesByKey[$edgeKey] = [pscustomobject]@{
            Source = $Origin
            RawReference = $RawReference
            ResolvedReference = $canonical
            ReferenceKind = $Kind
            ResourceId = $canonical
        }
    }

    if ($queuedResources.ContainsKey($canonical) -or $processedResources.ContainsKey($canonical)) { return }
    $queuedResources[$canonical] = $true
    $queue.Enqueue([pscustomobject]@{
        ResourceId = $canonical
        ResourceKind = $resourceKind
        Origin = $Origin
        ReferenceKind = $Kind
    })
}

function Resolve-Reference([string]$BaseLocation, [string]$Reference) {
    $reference = $Reference.Trim()
    if ([string]::IsNullOrWhiteSpace($reference) -or $reference.StartsWith('urn:', [StringComparison]::OrdinalIgnoreCase)) {
        return $null
    }

    if (Test-WebUri $reference) {
        return ([Uri]$reference).AbsoluteUri
    }

    if (Test-WebUri $BaseLocation) {
        try {
            return (New-Object Uri([Uri]$BaseLocation, $reference)).AbsoluteUri
        } catch {
            return $null
        }
    }

    if ([IO.Path]::IsPathRooted($reference)) {
        return [IO.Path]::GetFullPath($reference)
    }
    return [IO.Path]::GetFullPath((Join-Path (Split-Path $BaseLocation -Parent) $reference))
}

function Add-Edge([string]$BaseLocation, [string]$Origin, [string]$Kind, [string]$Reference) {
    if ([string]::IsNullOrWhiteSpace($Reference)) { return }
    $resolved = Resolve-Reference $BaseLocation $Reference
    if ($null -ne $resolved) {
        Add-Resource $resolved $Origin $Kind $Reference
    }
}

function Copy-LocalResource([string]$SourcePath) {
    $target = Get-LocalDownloadPath $SourcePath
    $parent = Split-Path $target -Parent
    New-Item -ItemType Directory -Path $parent -Force | Out-Null
    if ([IO.Path]::GetFullPath($target) -ne [IO.Path]::GetFullPath($SourcePath)) {
        Copy-Item -LiteralPath $SourcePath -Destination $target -Force
    }
    return $target
}

function Download-WebResource([string]$UriText) {
    $originalUri = [Uri]$UriText
    $target = Get-WebDownloadPath $originalUri
    if ([IO.File]::Exists($target) -and (Get-Item -LiteralPath $target).Length -gt 0) {
        $extension = [IO.Path]::GetExtension($target).ToLowerInvariant()
        $cachedContentType = switch ($extension) {
            '.xsd' { 'application/xml (cached)' }
            '.xml' { 'application/xml (cached)' }
            '.html' { 'text/html (cached)' }
            default { 'application/octet-stream (cached)' }
        }
        return [pscustomobject]@{
            Success = $true
            Path = $target
            FinalUri = $originalUri.AbsoluteUri
            StatusCode = 'cached'
            ContentType = $cachedContentType
            Error = $null
            Bytes = (Get-Item -LiteralPath $target).Length
        }
    }

    $candidateUris = @($originalUri)
    if ($originalUri.Scheme -eq 'http') {
        $httpsBuilder = New-Object UriBuilder($originalUri)
        $httpsBuilder.Scheme = 'https'
        if ($originalUri.Port -eq 80) { $httpsBuilder.Port = 443 }
        $candidateUris += $httpsBuilder.Uri
    }

    $lastError = $null
    foreach ($candidate in $candidateUris) {
        try {
            $parent = Split-Path $target -Parent
            New-Item -ItemType Directory -Path $parent -Force | Out-Null
            $wire = @(& curl.exe --location --fail --silent --show-error --max-time 90 `
                --user-agent 'ESRSTaxonomyReferenceResolver/1.0' `
                --output $target `
                --write-out '%{http_code}|%{content_type}|%{url_effective}' `
                $candidate.AbsoluteUri 2>&1)
            if ($LASTEXITCODE -ne 0) {
                if ([IO.File]::Exists($target) -and (Get-Item -LiteralPath $target).Length -eq 0) {
                    Remove-Item -LiteralPath $target -Force
                }
                throw ($wire -join ' ')
            }
            if (-not [IO.File]::Exists($target) -or (Get-Item -LiteralPath $target).Length -eq 0) {
                if ([IO.File]::Exists($target)) { Remove-Item -LiteralPath $target -Force }
                throw "Server returned an empty response body for $($candidate.AbsoluteUri)"
            }
            $wireResult = ($wire[-1] -split '\|', 3)
            $finalUri = if ($wireResult.Count -ge 3) { $wireResult[2] } else { $candidate.AbsoluteUri }
            $statusCode = if ($wireResult.Count -ge 1) { $wireResult[0] } else { $null }
            $contentType = if ($wireResult.Count -ge 2) { $wireResult[1] } else { $null }
            return [pscustomobject]@{
                Success = $true
                Path = $target
                FinalUri = $finalUri
                StatusCode = $statusCode
                ContentType = $contentType
                Error = $null
                Bytes = (Get-Item -LiteralPath $target).Length
            }
        } catch {
            $lastError = $_.Exception.Message
        }
    }

    return [pscustomobject]@{
        Success = $false
        Path = $null
        FinalUri = $null
        StatusCode = $null
        ContentType = $null
        Error = $lastError
        Bytes = 0
    }
}

function Get-XmlReader([byte[]]$Bytes) {
    $settings = New-Object System.Xml.XmlReaderSettings
    $settings.DtdProcessing = [System.Xml.DtdProcessing]::Ignore
    $settings.XmlResolver = $null
    $settings.IgnoreComments = $false
    $settings.IgnoreWhitespace = $false
    $memory = New-Object IO.MemoryStream(,$Bytes)
    $reader = [System.Xml.XmlReader]::Create($memory, $settings)
    return @($reader, $memory)
}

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

function Process-XmlBytes([byte[]]$Bytes, [string]$BaseLocation, [string]$Origin) {
    $readerAndStream = Get-XmlReader $Bytes
    $reader = $readerAndStream[0]
    $stream = $readerAndStream[1]
    try {
        $depth = 0
        $schemaLocationNamespace = 'http://www.w3.org/2001/XMLSchema-instance'
        $xmlSchemaNamespace = 'http://www.w3.org/2001/XMLSchema'
        while ($reader.Read()) {
            if ($reader.NodeType -ne [System.Xml.XmlNodeType]::Element) { continue }
            $elementLocalName = $reader.LocalName
            $elementNamespace = $reader.NamespaceURI
            $depth++
            if ($reader.HasAttributes) {
                while ($reader.MoveToNextAttribute()) {
                    $attributeName = $reader.LocalName
                    $attributeNamespace = $reader.NamespaceURI
                    $value = $reader.Value

                    if ($attributeNamespace -eq $schemaLocationNamespace -and
                        ($attributeName -eq 'schemaLocation' -or $attributeName -eq 'noNamespaceSchemaLocation')) {
                        if ($attributeName -eq 'schemaLocation') {
                            $tokens = $value -split '\s+' | Where-Object { $_ -ne '' }
                            for ($i = 1; $i -lt $tokens.Count; $i += 2) {
                                Add-Edge $BaseLocation $Origin 'schemaLocation' $tokens[$i]
                            }
                        } else {
                            Add-Edge $BaseLocation $Origin 'noNamespaceSchemaLocation' $value
                        }
                    } elseif (
                        $attributeName -eq 'schemaLocation' -and
                        [string]::IsNullOrEmpty($attributeNamespace) -and
                        $elementNamespace -eq $xmlSchemaNamespace -and
                        ($elementLocalName -eq 'import' -or $elementLocalName -eq 'include' -or $elementLocalName -eq 'redefine')
                    ) {
                        Add-Edge $BaseLocation $Origin "xs:$elementLocalName" $value
                    } elseif ($attributeName -eq 'href' -or $attributeName -eq 'src') {
                        Add-Edge $BaseLocation $Origin "$($reader.Name) attribute" $value
                    }

                    if ($attributeName -eq 'rewriteURI') {
                        # Not a document reference; retained by the source manifest only through its own href-like values.
                    }
                }
                $reader.MoveToElement() | Out-Null
            }

            if ($reader.LocalName -eq 'URI' -and -not $reader.IsEmptyElement) {
                $text = $reader.ReadElementContentAsString()
                Add-Edge $BaseLocation $Origin 'URI text content' $text
            } elseif ($reader.LocalName -eq 'publisherURL' -and -not $reader.IsEmptyElement) {
                $text = $reader.ReadElementContentAsString()
                Add-Edge $BaseLocation $Origin 'publisherURL text content' $text
            }
        }
    } finally {
        $reader.Dispose()
        $stream.Dispose()
    }
}

function Add-CatalogReferences([byte[]]$Bytes, [string]$BaseLocation, [string]$Origin) {
    $text = [Text.Encoding]::UTF8.GetString($Bytes)
    $doctypeMatches = [Regex]::Matches(
        $text,
        'SYSTEM\s+["'']([^"'']+)["'']',
        [Text.RegularExpressions.RegexOptions]::IgnoreCase
    )
    foreach ($match in $doctypeMatches) {
        Add-Edge $BaseLocation $Origin 'DTD SYSTEM identifier' $match.Groups[1].Value
    }
}

Add-Resource $entryPath 'seed' 'entry schema' $entryPath
$catalogPath = Join-Path $projectRootPath 'META-INF\catalog.xml'
$packagePath = Join-Path $projectRootPath 'META-INF\taxonomyPackage.xml'
if ([IO.File]::Exists($catalogPath)) { Add-Resource $catalogPath 'metadata seed' 'XML catalog' $catalogPath }
if ([IO.File]::Exists($packagePath)) { Add-Resource $packagePath 'metadata seed' 'taxonomy package' $packagePath }

while ($queue.Count -gt 0) {
    $item = $queue.Dequeue()
    $id = $item.ResourceId
    if ($processedResources.ContainsKey($id)) { continue }
    $processedResources[$id] = $true

    $bytes = $null
    $storedPath = $null
    $finalUri = $null
    $contentType = $null
    $status = $null
    $errorText = $null
    $baseLocation = $id

    if ($item.ResourceKind -eq 'local') {
        if (-not [IO.File]::Exists($id)) {
            $errorText = 'Local file does not exist'
        } else {
            try {
                $storedPath = Copy-LocalResource $id
                $bytes = [IO.File]::ReadAllBytes($id)
                $status = 'copied'
                $contentType = 'local'
            } catch {
                $errorText = $_.Exception.Message
            }
        }
    } else {
        $result = Download-WebResource $id
        $status = if ($result.Success) { 'downloaded' } else { 'failed' }
        if ($result.Success) {
            $storedPath = $result.Path
            $finalUri = $result.FinalUri
            $contentType = $result.ContentType
            $bytes = [IO.File]::ReadAllBytes($storedPath)
            $baseLocation = $finalUri
        } else {
            $errorText = $result.Error
        }
    }

    $downloadedResources[$id] = [pscustomobject]@{
        ResourceId = $id
        ResourceKind = $item.ResourceKind
        Origin = $item.Origin
        ReferenceKind = $item.ReferenceKind
        Status = $status
        FinalUri = $finalUri
        ContentType = $contentType
        DownloadPath = $storedPath
        Bytes = if ($null -ne $bytes) { $bytes.Length } else { 0 }
        Sha256 = $null
        IdenticalContentCopies = 1
        Error = $errorText
    }

    if ($null -eq $bytes -or $bytes.Length -eq 0) { continue }
    $downloadedResources[$id].Sha256 = if ($storedPath) { Get-FileSha256 $storedPath } else { $null }

    $headLength = [Math]::Min($bytes.Length, 4096)
    $head = [Text.Encoding]::UTF8.GetString($bytes, 0, $headLength)
    $looksXml = $head -match '^\s*(\uFEFF)?<(\?xml\b|[A-Za-z_][\w.:-]*(?:\s|>))'
    $extension = [IO.Path]::GetExtension($baseLocation.Split('?')[0]).ToLowerInvariant()
    if ($extension -in @('.xsd', '.xml', '.xbrl', '.linkbase', '.dtd') -or $looksXml) {
        Add-CatalogReferences $bytes $baseLocation $id
        if ($looksXml -and $extension -ne '.dtd') {
            try {
                Process-XmlBytes $bytes $baseLocation $id
            } catch {
                $downloadedResources[$id].Status = $downloadedResources[$id].Status + '; parse-failed'
                $downloadedResources[$id].Error = $_.Exception.Message
            }
        }
    }
}

$duplicateHashes = @($downloadedResources.Values | Where-Object Sha256 | Group-Object Sha256 | Where-Object Count -gt 1)
foreach ($group in $duplicateHashes) {
    foreach ($resource in $group.Group) {
        $resource.IdenticalContentCopies = $group.Count
    }
}

$resources = @($downloadedResources.Values)
$edges = @($edgesByKey.Values)

$manifestPath = Join-Path $downloadRootPath 'manifest.csv'
$edgesPath = Join-Path $downloadRootPath 'reference-edges.csv'
$statsPath = Join-Path $downloadRootPath 'download-summary.json'

$resources | Sort-Object ResourceId |
    Select-Object ResourceId, ResourceKind, Origin, ReferenceKind, Status, FinalUri, ContentType, DownloadPath, Bytes, Sha256, IdenticalContentCopies, Error |
    Export-Csv -LiteralPath $manifestPath -NoTypeInformation -Encoding UTF8

$edges | Sort-Object Source, ResolvedReference, RawReference |
    Select-Object Source, RawReference, ResolvedReference, ReferenceKind |
    Export-Csv -LiteralPath $edgesPath -NoTypeInformation -Encoding UTF8

$summary = [ordered]@{
    generatedAt = (Get-Date).ToString('o')
    entryFile = $entryPath
    uniqueResources = $resources.Count
    webResources = @($resources | Where-Object ResourceKind -eq 'web').Count
    localResources = @($resources | Where-Object ResourceKind -eq 'local').Count
    downloaded = @($resources | Where-Object Status -like 'downloaded*').Count
    copied = @($resources | Where-Object Status -like 'copied*').Count
    failed = @($resources | Where-Object { $_.Status -eq 'failed' -or $_.Status -like '*parse-failed*' }).Count
    duplicateContentGroups = $duplicateHashes.Count
    resourcesInDuplicateContentGroups = @($duplicateHashes | ForEach-Object { $_.Count } | Measure-Object -Sum).Sum
    uniqueReferenceEdges = $edges.Count
}
$summary | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $statsPath -Encoding UTF8

Write-Host ("Resolved {0} unique resources and {1} unique reference edges." -f $summary.uniqueResources, $summary.uniqueReferenceEdges)
Write-Host ("Downloaded: {0}; copied local: {1}; failed or parse-failed: {2}" -f $summary.downloaded, $summary.copied, $summary.failed)
Write-Host "Manifest: $manifestPath"
Write-Host "Edges: $edgesPath"
