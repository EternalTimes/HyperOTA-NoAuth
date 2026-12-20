# HyperOTA-NoAuth

移除 HyperOS 系统更新（com.android.updater 9.7.2）OTA 权限校验的 Xposed 模块。

## 规格

- libxposed API 102（minApiVersion=102，targetApiVersion=102，staticScope=true）
- 作用域：com.android.updater
- 包名：com.tiramisuccat.hyperotanoauth
- 显示名称：HyperOTA Extra
- 入口：com.tiramisuccat.hyperotanoauth.OtaNoAuthModule

## 拦截点

第一层，框架侧数据源：

| 拦截 | 位置 | 返回 |
| --- | --- | --- |
| 系统更新策略 | DevicePolicyManager.getSystemUpdatePolicy() | null |
| 企业策略 | com.miui.enterprise.RestrictionsHelper.hasRestriction() | false |
| 残留策略值 | SharedPreferencesImpl.getInt / getBoolean | systemUpdatePolicyType=-2，isPostponed / isFreeze=false |
| 服务端授权结果 | org.json.JSONObject.optInt("AuthResult") | 0 |

第二层，应用侧判定点：

| 拦截 | 位置 | 返回 |
| --- | --- | --- |
| 冻结期 | q0.D.c(Context) | false |
| 策略类型 | q0.D.e(Context) | -2 |
| 延期判定 | q0.D.d(Context, String) | false |
| 安装窗口 | q0.D.b(Context) | true |
| 企业策略判定 | q0.f.g(Context) | false |
| 账号权限等级 | f0.l.W0(int) / f0.l.r1(int) | true / false |
| 本地包在线校验 | f0.l.o1()，仅 G.Q3 / G.i1 调用点 | false |
| 解析兜底 | UpdateInfo.<init>(String, Context) | authResult=-1 改 0 |
| 校验兜底 | com.android.updater.x.b() | authResult=-1 改 0 |

本地包在线校验对应提示「更新包验证失败：ROM包处于内测中，请确认已经登录有内测权限的小米账户」。
关闭后本地安装包不再请求服务器校验，直接走本地安装分支。
调用点限定在 G.Q3 与 G.i1，更新地址选择与重启失败分支不受影响。

## 构建

- Gradle 10.0.0-20261219054510+0000（nightly）
- AGP 9.7.0-alpha01（内置 Kotlin，KGP 2.5.0）
- JDK 27（Zulu 27.0.1.1）
- 仓库：阿里云镜像（public / gradle-plugin / google）+ google()
- 命令：./gradlew :app:assembleRelease，产物为未签名 APK

JDK 28 EA（build 29）不可用：Gradle 解析版本目录时依赖的反射构造已被禁用，
开关 -Djdk.reflect.allowNonSerializableConstruction=true 在 28 EA 上无效。

## 签名

- 命令：./sign.ps1
- 签名工具：build-tools 38.0.0-rc2 的 apksigner
- APK Signature Scheme v1 / v2 / v3
- V3.2 混合签名：经典 ECDSA P-521 与后量子 ML-DSA-87 两个签名者
- V3.2 块目标 API 37（Android 17）
- v4 附属文件 .idsig 由 apksigner 默认生成，用于增量安装
- 密钥、血统、口令都在 keystore/，已 gitignore
- 血统由 tools/MakeLineage.java 生成，每个签名者一份单证书血统
- 旧 RSA-3072 / ML-DSA-65 密钥保留在 keystore/，用于重签旧包或后续血统轮换
- 签名密钥与旧版不同，升级前需先卸载旧版

## CI

- 工作流：.github/workflows/release.yml，签名作业绑定 signing 环境
- Linux 版签名脚本：sign.sh，密钥与口令经环境变量注入
- 环境、secrets 与加固说明见 docs/ci-signing.md

## 安装

1. 安装 release/HyperOTA-NoAuth-1.2.0.apk。
2. LSPosed 中启用模块，作用域 com.android.updater。
3. 重启系统更新或软重启。

## 限制

- 服务端不返回 ROM 数据时，客户端无法生成更新包。
- 本地安装仍由 recovery / update engine 校验包签名，模块不绕过这一层。
- 符号名取自 9.7.2；其他版本需重新核对 q0.D / q0.f / f0.l / com.android.updater.x / com.android.updater.G。
- 尚未真机验证。
