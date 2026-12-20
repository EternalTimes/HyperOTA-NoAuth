# CI 签名

方案：GitHub Actions Secrets + Environment 范围限制，无人工审批。
工作流 `.github/workflows/release.yml`，签名脚本 `sign.sh`。

## 前提

- 仓库已推送到 GitHub。
- `gh` 已登录且有仓库写权限。

## 一、Environment

- 名称：`signing`。
- 位置：仓库 Settings → Environments。
- 必需审批人：无。
- 部署分支与 tag 限制：仅 `main` 与 `v*`。
- 作用：签名作业 `sign` 绑定该环境，secrets 只对这个范围内的运行可见。
- 代价：能在 `main` 或 `v*` 触发工作流的人都能用到这些 secrets。

## 二、设置 Secrets

五个 secret 全部建在 `signing` 环境内，不要建在仓库级。

| Secret | 内容 |
| --- | --- |
| KEYSTORE_CLASSICAL_B64 | `keystore/classical-ec.p12` 的 base64 |
| KEYSTORE_PQC_B64 | `keystore/pqc-mldsa87.p12` 的 base64 |
| LINEAGE_CLASSICAL_B64 | `keystore/lineage-classical-ec.bin` 的 base64 |
| LINEAGE_PQC_B64 | `keystore/lineage-pqc-mldsa87.bin` 的 base64 |
| KS_PASSWORD | `keystore/password-p521.txt` 的内容 |

用 Python 子进程写入，字节不经 PowerShell 管道：

```python
import base64, pathlib, subprocess

ks = pathlib.Path("keystore")
files = {
    "KEYSTORE_CLASSICAL_B64": "classical-ec.p12",
    "KEYSTORE_PQC_B64": "pqc-mldsa87.p12",
    "LINEAGE_CLASSICAL_B64": "lineage-classical-ec.bin",
    "LINEAGE_PQC_B64": "lineage-pqc-mldsa87.bin",
}
for name, path in files.items():
    value = base64.b64encode((ks / path).read_bytes())
    subprocess.run(["gh", "secret", "set", name, "--env", "signing"], input=value, check=True)

value = (ks / "password-p521.txt").read_text(encoding="utf-8").strip().encode()
subprocess.run(["gh", "secret", "set", "KS_PASSWORD", "--env", "signing"], input=value, check=True)
```

- PowerShell 管道会给原生程序写 UTF-8 BOM 与 CRLF，secret 存进去就是坏值。
- 值经 stdin 传给 `gh`，不出现在命令行参数里。
- 工作流侧仍会过滤非 base64 字符与 BOM，作为兜底。
- 旧密钥 `classical.p12` / `pqc.p12` 不需要上传。

## 三、触发方式

- 手动：Actions → release → Run workflow。`publish=false` 只产出签名产物；`publish=true` 需填已存在的 tag，创建预发布。
- 推送 `v*` tag：自动构建、签名并创建预发布。
- 发布用 `gh release create --verify-tag`，tag 必须已存在于远端。

## 四、工作流行为

- build 作业：无 secrets，构建未签名 APK 并上传 artifact。
- sign 作业：绑定 `signing` 环境。
- 下载未签名 APK。
- 接受 SDK 许可，安装 build-tools 38.0.0-rc2；sdkmanager 失败时走直链下载并校验 SHA-1。
- 把密钥 base64 解码到 `$RUNNER_TEMP/ks`，`umask 077`，还原后校验非空。
- 调 `sign.sh` 签名，校验 v1 / v2 / v3.0 / v3.2。
- 比对两张证书的 SHA-256 指纹，不符即失败。
- `if: always()` 删除临时密钥。
- 上传签名 APK 与 `.idsig`。
- 按需创建预发布。

## 五、加固点

- 四个官方 action 固定到完整 commit SHA。
- `persist-credentials: false`，token 不留在 `.git/config`。
- 作业级权限：build 只读；sign 为 `contents: write`，仅用于发布附件。
- secrets 限定在 `signing` 环境，仅 `main` 与 `v*` 的运行可用。
- secrets 只在需要的步骤以 `env` 注入，不写进 `run` 正文。
- 口令用 `--ks-pass env:KS_PASS`，不进进程参数。
- 不使用 `pull_request_target`，fork PR 拿不到 secrets。
- 证书指纹常量写在工作流 `env`，签名后强制比对。
- 临时密钥在作业结束前删除。

## 六、运行结论

- tag `v1.2.0` 全流程跑通：构建、签名、校验、上传、创建预发布。
- sign 作业是新虚拟机，必须自行接受 SDK 许可；`build-tools;38.0.0-rc2` 用 `android-sdk-preview-license`。
- `sdkmanager` 装不上时改用直链 `build-tools_r38-rc2_linux.zip`，按 SHA-1 校验后解压到 `$ANDROID_HOME/build-tools/38.0.0-rc2`。
- 本地复核 CI 产物需要含 ML-DSA 的 JDK：Zulu 27 可用，系统默认 JDK 报 `ML-DSA KeyFactory not available`。
