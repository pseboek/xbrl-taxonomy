#requires -Version 7.0
using namespace System.Security.Cryptography.Pkcs
using namespace System.Security.Cryptography.X509Certificates

[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Package,
    [Parameter(Mandatory)][X509Certificate2]$Certificate,
    [switch]$Sign
)
$ErrorActionPreference = 'Stop'
$path = (Get-Item -LiteralPath $Package).FullName
$signature = "$path.p7s"
$cms = [SignedCms]::new([ContentInfo]::new([IO.File]::ReadAllBytes($path)), $true)
if ($Sign) {
    if (!$Certificate.HasPrivateKey) { throw 'Signing requires a private key.' }
    $signer = [CmsSigner]::new($Certificate)
    $signer.IncludeOption = [X509IncludeOption]::EndCertOnly
    $cms.ComputeSignature($signer)
    $cms.CheckSignature($true)
    $file = [IO.File]::Open($signature, [IO.FileMode]::CreateNew)
    try {
        $bytes = $cms.Encode()
        $file.Write($bytes, 0, $bytes.Length)
    } finally {
        $file.Dispose()
    }
} else {
    $cms.Decode([IO.File]::ReadAllBytes($signature))
    if ($cms.SignerInfos.Count -ne 1 -or !$Certificate.Equals($cms.SignerInfos[0].Certificate)) {
        throw 'Unexpected CMS signer.'
    }
    $cms.CheckSignature($true)
}
Write-Output "CMS: $signature"
