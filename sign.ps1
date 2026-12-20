# 用 v1 / v2 / v3 + V3.2 混合签名（经典 RSA + 后量子 ML-DSA-65）签名 release APK
# 依赖：keystore\classical.p12、keystore\pqc.p12、keystore\lineage-*.bin、keystore\password.txt
param(
    [string]$In = 'app\build\outputs\apk\release\app-release-unsigned.apk',
    [string]$Out = 'release\HyperOTA-NoAuth-1.2.0.apk'
)

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $MyInvocation.MyCommand.Path)

$apksigner = if ($env:APKSIGNER) { $env:APKSIGNER } else { 'X:\Android\sdk\build-tools\37.0.0\apksigner.bat' }
$env:HYPEROTA_KS_PASS = (Get-Content 'keystore\password.txt' -Raw).Trim()

$signArgs = @(
    'sign',
    '--v1-signing-enabled', 'true',
    '--v2-signing-enabled', 'true',
    '--v3-signing-enabled', 'true',
    '--ks', 'keystore\classical.p12',
    '--ks-key-alias', 'classical',
    '--ks-pass', 'env:HYPEROTA_KS_PASS',
    '--next-signer',
    '--ks', 'keystore\classical.p12',
    '--ks-key-alias', 'classical',
    '--ks-pass', 'env:HYPEROTA_KS_PASS',
    '--hybrid-signer-role', 'classical',
    '--signer-lineage', 'keystore\lineage-classical.bin',
    '--next-signer',
    '--ks', 'keystore\pqc.p12',
    '--ks-key-alias', 'pqc',
    '--ks-pass', 'env:HYPEROTA_KS_PASS',
    '--hybrid-signer-role', 'pqc',
    '--signer-lineage', 'keystore\lineage-pqc.bin',
    '--out', $Out,
    $In
)

& $apksigner @signArgs
if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed: $LASTEXITCODE" }

& $apksigner verify --verbose --print-certs $Out
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed: $LASTEXITCODE" }
