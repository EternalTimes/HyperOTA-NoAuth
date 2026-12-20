# 用 v1 / v2 / v3 + V3.2 混合签名（经典 ECDSA P-521 + 后量子 ML-DSA-87）签名 release APK
# 依赖：keystore\classical-ec.p12、keystore\pqc-mldsa87.p12、keystore\lineage-*.bin、keystore\password-p521.txt
# 签名工具：build-tools 38.0.0-rc2 的 apksigner（v3.2 混合块目标 API 37）
param(
    [string]$In = 'app\build\outputs\apk\release\app-release-unsigned.apk',
    [string]$Out = 'release\HyperOTA-NoAuth-1.2.0.apk'
)

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $MyInvocation.MyCommand.Path)

$apksigner = if ($env:APKSIGNER) { $env:APKSIGNER } else { 'X:\Android\sdk\build-tools\38.0.0-rc2\apksigner.bat' }
$env:HYPEROTA_KS_PASS = (Get-Content 'keystore\password-p521.txt' -Raw).Trim()

$signArgs = @(
    'sign',
    '--v1-signing-enabled', 'true',
    '--v2-signing-enabled', 'true',
    '--v3-signing-enabled', 'true',
    '--ks', 'keystore\classical-ec.p12',
    '--ks-key-alias', 'classical-ec',
    '--ks-pass', 'env:HYPEROTA_KS_PASS',
    '--next-signer',
    '--ks', 'keystore\classical-ec.p12',
    '--ks-key-alias', 'classical-ec',
    '--ks-pass', 'env:HYPEROTA_KS_PASS',
    '--hybrid-signer-role', 'classical',
    '--signer-lineage', 'keystore\lineage-classical-ec.bin',
    '--next-signer',
    '--ks', 'keystore\pqc-mldsa87.p12',
    '--ks-key-alias', 'pqc-mldsa87',
    '--ks-pass', 'env:HYPEROTA_KS_PASS',
    '--hybrid-signer-role', 'pqc',
    '--signer-lineage', 'keystore\lineage-pqc-mldsa87.bin',
    '--out', $Out,
    $In
)

& $apksigner @signArgs
if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed: $LASTEXITCODE" }

& $apksigner verify --verbose --print-certs $Out
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed: $LASTEXITCODE" }

# minSdk 26 时默认校验不检查 v1，这里强制按 API 21 校验 v1
& $apksigner verify --min-sdk-version 21 $Out
if ($LASTEXITCODE -ne 0) { throw "apksigner v1 verify failed: $LASTEXITCODE" }
