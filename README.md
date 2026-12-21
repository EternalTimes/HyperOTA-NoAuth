# HyperOTA-NoAuth

移除 HyperOS 系统更新（`com.android.updater`）OTA 权限校验的 Xposed 模块。

## 安装

要求：支持 libxposed API 102 的框架（如 LSPosed），`arm64-v8a` 设备。

1. 安装最新 Release 中的 APK。
2. 在 LSPosed 中启用 **HyperOTA Extra**，作用域选择 `com.android.updater`。
3. 重启系统更新或软重启。

## 限制

- 服务端不返回 ROM 数据时，客户端无法生成更新包。
- 不绕过 recovery / update engine 的包签名校验。

## 许可证

[AGPL-3.0](LICENSE)（仅第 3 版）。依赖 DexKit（Apache-2.0），思路参考 HyperCeiler（AGPL-3.0）。
