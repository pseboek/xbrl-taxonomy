[CmdletBinding()]
param(
    [string]$ProjectRoot = $PSScriptRoot
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 2.0

$root = [IO.Path]::GetFullPath($ProjectRoot)
$taxonomyDir = Join-Path $root 'xbrl.efrag.org\taxonomy\esrs\2026-08-30'
$downloadRoot = Join-Path $root 'downloads'
$schemaPath = Join-Path $taxonomyDir 'esrs.xsd'
$manifestPath = Join-Path $downloadRoot 'manifest.csv'
$edgesPath = Join-Path $downloadRoot 'reference-edges.csv'

function Load-XmlDocument([string]$Path) {
    $settings = New-Object System.Xml.XmlReaderSettings
    $settings.DtdProcessing = [System.Xml.DtdProcessing]::Ignore
    $settings.XmlResolver = $null
    $stream = [IO.File]::OpenRead($Path)
    $reader = [System.Xml.XmlReader]::Create($stream, $settings)
    try {
        $document = New-Object System.Xml.XmlDocument
        $document.XmlResolver = $null
        $document.Load($reader)
        return $document
    } finally {
        $reader.Dispose()
        $stream.Dispose()
    }
}

function Get-Attribute([System.Xml.XmlElement]$Element, [string]$LocalName) {
    foreach ($attribute in $Element.Attributes) {
        if ($attribute.LocalName -eq $LocalName) { return $attribute.Value }
    }
    return $null
}

function Get-LocalNameCounts([System.Xml.XmlNodeList]$Nodes) {
    $counts = @{}
    foreach ($node in $Nodes) {
        if (-not $counts.ContainsKey($node.LocalName)) { $counts[$node.LocalName] = 0 }
        $counts[$node.LocalName]++
    }
    return $counts
}

function New-FileMetric([string]$Path) {
    $document = Load-XmlDocument $Path
    $all = $document.SelectNodes('//*')
    $text = [IO.File]::ReadAllText($Path)
    return [ordered]@{
        path = $Path
        bytes = (Get-Item -LiteralPath $Path).Length
        lines = ($text -split "`n").Count
        rootElement = $document.DocumentElement.LocalName
        rootNamespace = $document.DocumentElement.NamespaceURI
        elementCount = $all.Count
        xmlWellFormed = $true
        elementNameCounts = (Get-LocalNameCounts $all)
    }
}

$schema = Load-XmlDocument $schemaPath
$schemaElements = @($schema.DocumentElement.SelectNodes("./*[local-name()='element' and namespace-uri()='http://www.w3.org/2001/XMLSchema']"))
$conceptById = @{}
$duplicateConceptIds = @()
foreach ($concept in $schemaElements) {
    $id = Get-Attribute $concept 'id'
    if (-not $id) { continue }
    if ($conceptById.ContainsKey($id)) { $duplicateConceptIds += $id }
    else { $conceptById[$id] = $concept }
}

$concepts = foreach ($concept in $schemaElements) {
    [pscustomobject]@{
        Id = Get-Attribute $concept 'id'
        Name = Get-Attribute $concept 'name'
        Type = Get-Attribute $concept 'type'
        SubstitutionGroup = Get-Attribute $concept 'substitutionGroup'
        PeriodType = Get-Attribute $concept 'periodType'
        Abstract = (Get-Attribute $concept 'abstract') -eq 'true'
        Nillable = (Get-Attribute $concept 'nillable') -eq 'true'
        EnumerationLinkrole = Get-Attribute $concept 'linkrole'
        EnumerationDomain = Get-Attribute $concept 'domain'
    }
}

function Count-By($InputObject, [string]$Property) {
    $result = [ordered]@{}
    foreach ($group in @($InputObject | Group-Object $Property | Sort-Object Count -Descending)) {
        $key = if ($null -eq $group.Name -or $group.Name -eq '') { '(none)' } else { $group.Name }
        $result[$key] = $group.Count
    }
    return $result
}

$roleTypes = @($schema.SelectNodes("//*[local-name()='roleType']"))
$linkbaseRefs = @($schema.SelectNodes("//*[local-name()='linkbaseRef']"))
$imports = @($schema.SelectNodes("/*[local-name()='schema']/*[local-name()='import']"))

$taxonomyFiles = @(Get-ChildItem -LiteralPath $taxonomyDir -File | Sort-Object Name | Select-Object -ExpandProperty FullName)
$localFiles = @(
    (Join-Path $root 'META-INF\catalog.xml')
    (Join-Path $root 'META-INF\taxonomyPackage.xml')
) + $taxonomyFiles
$localFiles = @($localFiles | Select-Object -Unique)

$fileMetrics = [ordered]@{}
$linkbaseMetrics = [ordered]@{}
$unresolvedLocators = @()
$brokenArcEndpoints = @()
$locatorTargetsByFile = @{}

foreach ($path in $localFiles) {
    if (-not [IO.File]::Exists($path)) { continue }
    $metric = New-FileMetric $path
    $fileMetrics[[IO.Path]::GetRelativePath($root, $path)] = $metric
    $extension = [IO.Path]::GetExtension($path).ToLowerInvariant()
    if ($extension -ne '.xml' -or (Split-Path $path -Leaf) -eq 'catalog.xml' -or (Split-Path $path -Leaf) -eq 'taxonomyPackage.xml') { continue }

    $document = Load-XmlDocument $path
    $locators = @($document.SelectNodes("//*[local-name()='loc']"))
    $arcs = @($document.SelectNodes("//*[contains(local-name(),'Arc') and local-name()!='arcroleRef']"))
    $resources = @($document.SelectNodes("//*[local-name()='label' or local-name()='reference']"))
    $links = @($document.SelectNodes("//*[local-name()='presentationLink' or local-name()='definitionLink' or local-name()='calculationLink' or local-name()='labelLink' or local-name()='referenceLink']"))
    $locatorLabels = @{}
    $endpointLabels = @{}
    $uniqueTargets = @{}
    foreach ($labelledElement in @($document.SelectNodes('//*'))) {
        $endpointLabel = Get-Attribute $labelledElement 'label'
        if ($endpointLabel) { $endpointLabels[$endpointLabel] = $true }
    }
    foreach ($locator in $locators) {
        $href = Get-Attribute $locator 'href'
        $label = Get-Attribute $locator 'label'
        if ($label) {
            if (-not $locatorLabels.ContainsKey($label)) { $locatorLabels[$label] = 0 }
            $locatorLabels[$label]++
        }
        if ($href -and $href -match '#(.+)$') {
            $fragment = $Matches[1]
            $uniqueTargets[$fragment] = $true
            if ($href -like 'esrs.xsd#*' -and -not $conceptById.ContainsKey($fragment)) {
                $unresolvedLocators += [pscustomobject]@{ File = (Split-Path $path -Leaf); Href = $href; Fragment = $fragment }
            }
        }
    }
    foreach ($arc in $arcs) {
        $from = Get-Attribute $arc 'from'
        $to = Get-Attribute $arc 'to'
        if ($from -and -not $endpointLabels.ContainsKey($from)) {
            $brokenArcEndpoints += [pscustomobject]@{ File = (Split-Path $path -Leaf); EndpointType = 'from'; Label = $from }
        }
        if ($to -and -not $endpointLabels.ContainsKey($to)) {
            $brokenArcEndpoints += [pscustomobject]@{ File = (Split-Path $path -Leaf); EndpointType = 'to'; Label = $to }
        }
    }

    $arcroles = Count-By ($arcs | ForEach-Object { [pscustomobject]@{ Arcrole = Get-Attribute $_ 'arcrole' } }) 'Arcrole'
    $roles = Count-By ($links | ForEach-Object { [pscustomobject]@{ Role = Get-Attribute $_ 'role' } }) 'Role'
    $kind = (Split-Path $path -Leaf)
    $locatorTargetsByFile[$kind] = @($uniqueTargets.Keys)
    $linkbaseMetrics[$kind] = [ordered]@{
        locators = $locators.Count
        uniqueFragmentTargets = $uniqueTargets.Count
        uniqueLocatorLabels = $locatorLabels.Count
        duplicateLocatorLabels = @($locatorLabels.Values | Where-Object { $_ -gt 1 }).Count
        resources = $resources.Count
        arcs = $arcs.Count
        extendedLinks = $links.Count
        roles = $roles
        arcroles = $arcroles
    }
}

$conceptTypeGroups = Count-By $concepts 'Type'
$periodGroups = Count-By $concepts 'PeriodType'
$substitutionGroups = Count-By $concepts 'SubstitutionGroup'
$labelTargets = @($locatorTargetsByFile['label-en.xml'])
$referenceTargets = @($locatorTargetsByFile['esrs-reference.xml'])
$presentationTargets = @($locatorTargetsByFile['esrs-presentation.xml'])
$definitionTargets = @($locatorTargetsByFile['esrs-definition.xml'])
$calculationTargets = @($locatorTargetsByFile['esrs-calculation.xml'])

$manifest = @(Import-Csv -LiteralPath $manifestPath)
$edges = @(Import-Csv -LiteralPath $edgesPath)
$webManifest = @($manifest | Where-Object ResourceKind -eq 'web')
$webEdges = @($edges | Where-Object ResolvedReference -match '^https?://')

$webHostCounts = [ordered]@{}
foreach ($resource in $webManifest) {
    $uri = [Uri]$resource.ResourceId
    if (-not $webHostCounts.Contains($uri.Host)) { $webHostCounts[$uri.Host] = 0 }
    $webHostCounts[$uri.Host]++
}

$externalSchemas = @($webManifest | Where-Object { ([Uri]$_.ResourceId).AbsolutePath -match '\.xsd$' })
$schemaDependencyDetails = @()
foreach ($resource in $externalSchemas) {
    $item = [ordered]@{
        uri = $resource.ResourceId
        path = $resource.DownloadPath
        bytes = [long]$resource.Bytes
        status = $resource.Status
        imports = 0
        includes = 0
        linkbaseRefs = 0
    }
    if ($resource.Status -like 'downloaded*' -and (Test-Path -LiteralPath $resource.DownloadPath)) {
        try {
            $doc = Load-XmlDocument $resource.DownloadPath
            $item.imports = @($doc.SelectNodes("//*[local-name()='import']")).Count
            $item.includes = @($doc.SelectNodes("//*[local-name()='include']")).Count
            $item.linkbaseRefs = @($doc.SelectNodes("//*[local-name()='linkbaseRef']")).Count
            $item.xmlWellFormed = $true
        } catch {
            $item.xmlWellFormed = $false
            $item.parseError = $_.Exception.Message
        }
    }
    $schemaDependencyDetails += [pscustomobject]$item
}

$recursiveWebSourceCount = @($webEdges | ForEach-Object Source | Where-Object { $_ -match '^https?://' } | Sort-Object -Unique).Count
$directEntryWebCount = @($webEdges | Where-Object Source -eq $schemaPath).Count

$downloadedBytes = @($manifest | Where-Object DownloadPath | ForEach-Object { [long]$_.Bytes } | Measure-Object -Sum).Sum
$externalBytes = @($webManifest | Where-Object DownloadPath | ForEach-Object { [long]$_.Bytes } | Measure-Object -Sum).Sum
$allLocalBytes = @($fileMetrics.Values | ForEach-Object { [long]$_.bytes } | Measure-Object -Sum).Sum

$analysis = [ordered]@{
    generatedAt = (Get-Date).ToString('o')
    projectRoot = $root
    entrySchema = $schemaPath
    package = [ordered]@{
        localXmlAndXsdFiles = $localFiles.Count
        allLocalBytes = $allLocalBytes
        externalResources = $webManifest.Count
        externalBytes = $externalBytes
        uniqueReferenceEdges = $edges.Count
        recursiveWebEdgeSources = $recursiveWebSourceCount
        directWebEdgesFromEntrySchema = $directEntryWebCount
        failedResources = @($manifest | Where-Object Status -eq 'failed').Count
    }
    schema = [ordered]@{
        targetNamespace = (Get-Attribute $schema.DocumentElement 'targetNamespace')
        imports = $imports.Count
        importedSchemaLocations = @($imports | ForEach-Object { Get-Attribute $_ 'schemaLocation' } | Sort-Object)
        linkbaseRefs = $linkbaseRefs.Count
        linkbaseLocations = @($linkbaseRefs | ForEach-Object { Get-Attribute $_ 'href' } | Sort-Object)
        concepts = $concepts.Count
        reportableConcepts = @($concepts | Where-Object { -not $_.Abstract -and $_.SubstitutionGroup -ne 'xbrldt:hypercubeItem' -and $_.SubstitutionGroup -ne 'xbrldt:dimensionItem' }).Count
        abstractConcepts = @($concepts | Where-Object Abstract).Count
        nillableConcepts = @($concepts | Where-Object Nillable).Count
        enumerationConcepts = @($concepts | Where-Object EnumerationLinkrole).Count
        duplicateConceptIds = @($duplicateConceptIds | Sort-Object -Unique)
        roleTypes = $roleTypes.Count
        periodTypes = $periodGroups
        substitutionGroups = $substitutionGroups
        dataTypes = $conceptTypeGroups
        conceptsInLabelLinkbase = $labelTargets.Count
        conceptsInReferenceLinkbase = $referenceTargets.Count
        conceptsInPresentationLinkbase = $presentationTargets.Count
        conceptsInDefinitionLinkbase = $definitionTargets.Count
        conceptsInCalculationLinkbase = $calculationTargets.Count
    }
    linkbases = $linkbaseMetrics
    integrity = [ordered]@{
        unresolvedLocatorCount = $unresolvedLocators.Count
        unresolvedLocators = $unresolvedLocators
        brokenArcEndpointCount = $brokenArcEndpoints.Count
        brokenArcEndpoints = $brokenArcEndpoints
    }
    webReferences = [ordered]@{
        hostCounts = $webHostCounts
        downloadedSchemas = $externalSchemas.Count
        schemaDependencies = $schemaDependencyDetails
    }
    localFiles = $fileMetrics
}

$analysisPath = Join-Path $downloadRoot 'technical-analysis.json'
$integrityPath = Join-Path $downloadRoot 'integrity-findings.csv'
$analysis | ConvertTo-Json -Depth 12 | Set-Content -LiteralPath $analysisPath -Encoding UTF8
$integrityRows = @(
    $unresolvedLocators | ForEach-Object { [pscustomobject]@{ Type = 'unresolved-locator'; File = $_.File; Reference = $_.Href; Detail = $_.Fragment } }
    $brokenArcEndpoints | ForEach-Object { [pscustomobject]@{ Type = 'broken-arc-endpoint'; File = $_.File; Reference = $_.Label; Detail = $_.EndpointType } }
)
$integrityRows | Export-Csv -LiteralPath $integrityPath -NoTypeInformation -Encoding UTF8

Write-Host "Technical analysis: $analysisPath"
Write-Host "Integrity findings: $integrityPath"
