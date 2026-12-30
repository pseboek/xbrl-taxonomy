#requires -Version 7.0
using namespace System.Security.Cryptography
using namespace System.Security.Cryptography.X509Certificates

$ErrorActionPreference = 'Stop'
$path = [IO.Path]::GetTempFileName()
$key = [RSA]::Create(2048)
$request = [CertificateRequest]::new('CN=Temporary test', $key, [HashAlgorithmName]::SHA256, [RSASignaturePadding]::Pkcs1)
$cert = $request.CreateSelfSigned([DateTimeOffset]::Now.AddMinutes(-1), [DateTimeOffset]::Now.AddMinutes(5))
try {
    [IO.File]::WriteAllText($path, 'original')
    & "$PSScriptRoot\package-signature.ps1" $path $cert -Sign
    & "$PSScriptRoot\package-signature.ps1" $path $cert
    [IO.File]::WriteAllText($path, 'changed')
    try {
        & "$PSScriptRoot\package-signature.ps1" $path $cert
        throw 'Accepted modified content'
    } catch [CryptographicException] {
        Write-Output 'Modified content rejected'
    }
} finally {
    $cert.Dispose()
    $key.Dispose()
    [IO.File]::Delete($path)
    [IO.File]::Delete("$path.p7s")
}
