# 构建与签名

## 构建

- Gradle 10.0.0-20261219054510+0000（nightly）
- AGP 9.7.0-alpha01（内置 Kotlin，KGP 2.5.0）
- JDK 27（Zulu 27.0.1.1）
- 仓库：阿里云镜像（public / gradle-plugin / google）+ google()
- 命令：`./gradlew :app:assembleRelease`，产物为未签名 APK

JDK 28 EA（build 29）不可用：Gradle 解析版本目录时依赖的反射构造已被禁用，
开关 `-Djdk.reflect.allowNonSerializableConstruction=true` 在 28 EA 上无效。

## 签名

- 命令：`./sign.ps1`
- 签名工具：build-tools 38.0.0-rc2 的 apksigner
- APK Signature Scheme v1 / v2 / v3
- V3.2 混合签名：经典 ECDSA P-521 与后量子 ML-DSA-87 两个签名者
- V3.2 块目标 API 37（Android 17）
- v4 附属文件 `.idsig` 由 apksigner 默认生成，用于增量安装
- 密钥、血统、口令都在 `keystore/`，已 gitignore
- 血统由 `tools/MakeLineage.java` 生成，每个签名者一份单证书血统
- 旧 RSA-3072 / ML-DSA-65 密钥保留在 `keystore/`，用于重签旧包或后续血统轮换
- 签名密钥与旧版不同，升级前需先卸载旧版
