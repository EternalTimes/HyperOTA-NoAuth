# CI 签名

方案：GitHub Actions Secrets + Environment 审批门控。
工作流 `.github/workflows/release.yml`，签名脚本 `sign.sh`。

## 前提

- 仓库已推送到 GitHub。
- `gh` 已登录且有仓库写权限。

## 一、创建 Environment

- 名称：`signing`。
- 位置：仓库 Settings → Environments → New environment。
- 必需审批人：至少一人。
- 部署分支与 tag 限制：仅 `main` 与 `v*`。
- 作用：签名作业 `sign` 绑定该环境，未审批不执行，secrets 也不注入。

## 二、设置 Secrets

五个 secret 全部建在 `signing` 环境内，不要建在仓库级。

| Secret | 内容 |
| --- | --- |
| KEYSTORE_CLASSICAL_B64 | `keystore/classical-ec.p12` 的 base64 |
| KEYSTORE_PQC_B64 | `keystore/pqc-mldsa87.p12` 的 base64 |
| LINEAGE_CLASSICAL_B64 | `keystore/lineage-classical-ec.bin` 的 base64 |
| LINEAGE_PQC_B64 | `keystore/lineage-pqc-mldsa87.bin` 的 base64 |
| KS_PASSWORD | `keystore/password-p521.txt` 的内容 |

在仓库根目录执行（PowerShell）：

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes('keystore\classical-ec.p12')) | gh secret set KEYSTORE_CLASSICAL_B64 --env signing
[Convert]::ToBase64String([IO.File]::ReadAllBytes('keystore\pqc-mldsa87.p12')) | gh secret set KEYSTORE_PQC_B64 --env signing
[Convert]::ToBase64String([IO.File]::ReadAllBytes('keystore\lineage-classical-ec.bin')) | gh secret set LINEAGE_CLASSICAL_B64 --env signing
[Convert]::ToBase64String([IO.File]::ReadAllBytes('keystore\lineage-pqc-mldsa87.bin')) | gh secret set LINEAGE_PQC_B64 --env signing
Get-Content keystore\password-p521.txt -Raw | gh secret set KS_PASSWORD --env signing
```

- 值经管道传给 `gh`，不出现在命令行参数里。
- 旧密钥 `classical.p12` / `pqc.p12` 不需要上传。

## 三、触发方式

- 手动：Actions → release → Run workflow。`publish=false` 只产出签名产物；`publish=true` 需填已存在的 tag，创建预发布。
- 推送 `v*` tag：自动构建、签名并创建预发布，仍需环境审批。
- 发布用 `gh release create --verify-tag`，tag 必须已存在于远端。

## 四、工作流行为

- build 作业：无 secrets，构建未签名 APK 并上传 artifact。
- sign 作业：绑定 `signing` 环境。
- 下载未签名 APK。
- 接受 SDK 许可，安装 build-tools 38.0.0-rc2；sdkmanager 失败时走直链下载并校验 SHA-1。
- 把密钥 base64 解码到 `$RUNNER_TEMP/ks`，`umask 077`。
- 调 `sign.sh` 签名，校验 v1 / v2 / v3.0 / v3.2。
- 比对两张证书的 SHA-256 指纹，不符即失败。
- `if: always()` 删除临时密钥。
- 上传签名 APK 与 `.idsig`。
- 按需创建预发布。

## 五、加固点

- 四个官方 action 固定到完整 commit SHA。
- `persist-credentials: false`，token 不留在 `.git/config`。
- 作业级权限：build 只读；sign 为 `contents: write`，仅用于发布附件。
- secrets 只在需要的步骤以 `env` 注入，不写进 `run` 正文。
- 口令用 `--ks-pass env:KS_PASS`，不进进程参数。
- 不使用 `pull_request_target`，fork PR 拿不到 secrets。
- 证书指纹常量写在工作流 `env`，签名后强制比对。
- 临时密钥在作业结束前删除。

## 六、首跑结论

- build 作业通过：Zulu 27 可用，`./gradlew :app:assembleRelease` 可跑，平台 37 由 AGP 自动下载。
- sign 作业是新虚拟机，必须自行接受 SDK 许可；`build-tools;38.0.0-rc2` 用 `android-sdk-preview-license`。
- `sdkmanager` 装不上时改用直链 `build-tools_r38-rc2_linux.zip`，按 SHA-1 校验后解压到 `$ANDROID_HOME/build-tools/38.0.0-rc2`。
- 签名与发布步骤尚未在 CI 跑通。
