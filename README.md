# HyperOTA-NoAuth

移除 HyperOS 系统更新（com.android.updater）OTA 权限校验的 Xposed 模块。

## 规格

- libxposed API 102（minApiVersion=102，targetApiVersion=102，staticScope=true）
- 作用域：com.android.updater
- 包名：com.tiramisuccat.hyperotanoauth
- 显示名称：HyperOTA Extra
- 入口：com.tiramisuccat.hyperotanoauth.OtaNoAuthModule
- 依赖：DexKit 2.3.1（Apache-2.0 / LGPL-3.0 双许可，按 Apache-2.0 使用），仅打包 arm64-v8a 原生库

## 安装

1. 安装最新 Release 附件 APK。
2. LSPosed 中启用模块，作用域 com.android.updater。
3. 重启系统更新或软重启。

## 跨版本

- 第一层拦框架侧数据源，类名与签名不随混淆变化，跨版本稳定。
- 第二层的混淆成员由 OtaResolver 定位：DexKit 按特征串查询 → 9.7.2 符号表兜底 → 放弃并写日志。
- 命中零个或多个都放弃，不盲取第一个。
- 拦截点与定位特征见 docs/interception.md。

## 限制

- 服务端不返回 ROM 数据时，客户端无法生成更新包。
- 本地安装仍由 recovery / update engine 校验包签名，模块不绕过这一层。
- 策略类（q0.D / q0.f）仍按 9.7.2 符号钩取，换版本失效时只降级，第一层继续兜底。
- 尚未真机验证；DexKit 解析结果需看真机日志确认。
- DexKit 无桌面原生库，解析逻辑无法在 PC 上离线验证。

## 构建与签名

- 构建：`./gradlew :app:assembleRelease`
- 签名：`./sign.ps1`
- 环境与签名细节见 docs/build-signing.md。

## 许可证

AGPL-3.0（仅第 3 版），全文见 `LICENSE`。

- 依赖 DexKit 为 Apache-2.0 / LGPL-3.0 双许可，本项目按 Apache-2.0 使用，不受其约束。
- 思路参考 HyperCeiler（AGPL-3.0），未复制其代码。

## CI

- 推送 `v*` tag 或手动触发 `.github/workflows/release.yml`，自动构建、签名并创建预发布。
- 说明见 docs/ci-signing.md。
