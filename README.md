# HyperOTA-NoAuth

移除 HyperOS 系统更新（com.android.updater 9.7.2）OTA 权限校验的 Xposed 模块。

## 规格

- libxposed API 102（minApiVersion=102，targetApiVersion=102，staticScope=true）
- 作用域：com.android.updater
- 包名：com.tiramisuccat.hyperotanoauth
- 显示名称：HyperOTA Extra
- 入口：com.tiramisuccat.hyperotanoauth.OtaNoAuthModule

## 安装

1. 安装 release/HyperOTA-NoAuth-1.2.0.apk。
2. LSPosed 中启用模块，作用域 com.android.updater。
3. 重启系统更新或软重启。

## 限制

- 服务端不返回 ROM 数据时，客户端无法生成更新包。
- 本地安装仍由 recovery / update engine 校验包签名，模块不绕过这一层。
- 符号名取自 9.7.2；其他版本需重新核对，见 docs/interception.md。
- 尚未真机验证。

## 构建与签名

- 构建：`./gradlew :app:assembleRelease`
- 签名：`./sign.ps1`
- 环境与签名细节见 docs/build-signing.md。

## CI

- 推送 `v*` tag 或手动触发 `.github/workflows/release.yml`，自动构建、签名并创建预发布。
- 说明见 docs/ci-signing.md。
