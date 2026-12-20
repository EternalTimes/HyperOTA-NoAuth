# HyperOTA-NoAuth

移除 HyperOS 系统更新（com.android.updater 9.7.2）OTA 权限校验的 Xposed 模块。

## 规格

- libxposed API 102（minApiVersion=102，targetApiVersion=102，staticScope=true）
- 作用域：com.android.updater
- 入口：com.hyperota.noauth.OtaNoAuthModule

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
| 解析兜底 | UpdateInfo.<init>(String, Context) | authResult=-1 改 0 |
| 校验兜底 | com.android.updater.x.b() | authResult=-1 改 0 |

## 构建

- Gradle 10.0.0-20261219054510+0000（nightly）
- AGP 9.7.0-alpha01（内置 Kotlin，KGP 2.5.0）
- JDK 27（Zulu 27.0.1.1）
- 仓库：阿里云镜像（public / gradle-plugin / google）+ google()
- 命令：./gradlew :app:assembleRelease
- 产物：app/build/outputs/apk/release/app-release.apk

JDK 28 EA（build 29）不可用：Gradle 解析版本目录时依赖的反射构造已被禁用，
开关 -Djdk.reflect.allowNonSerializableConstruction=true 在 28 EA 上无效。

## 安装

1. 安装 release/HyperOTA-NoAuth-1.0.0.apk。
2. LSPosed 中启用模块，作用域 com.android.updater。
3. 重启系统更新或软重启。

## 限制

- 服务端不返回 ROM 数据时，客户端无法生成更新包。
- 符号名取自 9.7.2；其他版本需重新核对 q0.D / q0.f / f0.l / com.android.updater.x。
- 尚未真机验证。
