#!/usr/bin/env bash
# v1 / v2 / v3 + V3.2 混合签名（经典 ECDSA P-521 + 后量子 ML-DSA-87）。
# 密钥与口令全部通过环境变量传入；不读仓库内文件，不打印口令。
#
# 必需环境变量：
#   APKSIGNER          apksigner 可执行文件
#   KS_CLASSICAL       经典密钥库（PKCS12）
#   KS_PQC             后量子密钥库（PKCS12）
#   LINEAGE_CLASSICAL  经典签名者血统
#   LINEAGE_PQC        后量子签名者血统
#   KS_PASS            密钥库与密钥口令
#   IN_APK             未签名 APK
#   OUT_APK            输出 APK
# 可选环境变量：
#   ALIAS_CLASSICAL    默认 classical-ec
#   ALIAS_PQC          默认 pqc-mldsa87
#   EXPECTED_CLASSICAL_SHA256  设置后校验经典证书指纹
#   EXPECTED_PQC_SHA256        设置后校验后量子证书指纹

set -euo pipefail

: "${APKSIGNER:?缺少 APKSIGNER}"
: "${KS_CLASSICAL:?缺少 KS_CLASSICAL}"
: "${KS_PQC:?缺少 KS_PQC}"
: "${LINEAGE_CLASSICAL:?缺少 LINEAGE_CLASSICAL}"
: "${LINEAGE_PQC:?缺少 LINEAGE_PQC}"
: "${KS_PASS:?缺少 KS_PASS}"
: "${IN_APK:?缺少 IN_APK}"
: "${OUT_APK:?缺少 OUT_APK}"

ALIAS_CLASSICAL="${ALIAS_CLASSICAL:-classical-ec}"
ALIAS_PQC="${ALIAS_PQC:-pqc-mldsa87}"

mkdir -p "$(dirname "$OUT_APK")"

"$APKSIGNER" sign \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --ks "$KS_CLASSICAL" --ks-key-alias "$ALIAS_CLASSICAL" --ks-pass env:KS_PASS \
  --next-signer \
  --ks "$KS_CLASSICAL" --ks-key-alias "$ALIAS_CLASSICAL" --ks-pass env:KS_PASS \
    --hybrid-signer-role classical --signer-lineage "$LINEAGE_CLASSICAL" \
  --next-signer \
  --ks "$KS_PQC" --ks-key-alias "$ALIAS_PQC" --ks-pass env:KS_PASS \
    --hybrid-signer-role pqc --signer-lineage "$LINEAGE_PQC" \
  --out "$OUT_APK" \
  "$IN_APK"

verify_out="$("$APKSIGNER" verify --verbose --print-certs "$OUT_APK" 2>&1)"
printf '%s\n' "$verify_out"

# minSdk 26 时默认校验不检查 v1，这里强制按 API 21 校验
"$APKSIGNER" verify --min-sdk-version 21 "$OUT_APK"

if [ -n "${EXPECTED_CLASSICAL_SHA256:-}" ]; then
  printf '%s' "$verify_out" | grep -q "$EXPECTED_CLASSICAL_SHA256" || { echo "经典证书指纹不符" >&2; exit 1; }
fi

if [ -n "${EXPECTED_PQC_SHA256:-}" ]; then
  printf '%s' "$verify_out" | grep -q "$EXPECTED_PQC_SHA256" || { echo "后量子证书指纹不符" >&2; exit 1; }
fi
