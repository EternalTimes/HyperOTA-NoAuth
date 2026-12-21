# 拦截点

混淆成员不写死符号：由 `OtaResolver` 先按特征串用 DexKit 定位，失败回退 9.7.2 符号表，再失败则放弃并写日志。

## 第一层：框架侧数据源（跨版本稳定）

| 拦截 | 位置 | 返回 |
| --- | --- | --- |
| 系统更新策略 | DevicePolicyManager.getSystemUpdatePolicy() | null |
| 企业策略 | com.miui.enterprise.RestrictionsHelper.hasRestriction() | false |
| 残留策略值 | SharedPreferencesImpl.getInt / getBoolean | systemUpdatePolicyType=-2，isPostponed / isFreeze=false |
| 服务端授权结果 | org.json.JSONObject.optInt("AuthResult") | 0 |

## 第二层：应用侧判定点

| 拦截 | 定位方式 | 返回 |
| --- | --- | --- |
| 冻结期 | 符号 q0.D.c(Context) | false |
| 策略类型 | 符号 q0.D.e(Context) | -2 |
| 延期判定 | 符号 q0.D.d(Context, String) | false |
| 安装窗口 | 符号 q0.D.b(Context) | true |
| 企业策略判定 | 符号 q0.f.g(Context) | false |
| 账号权限等级 | 符号 f0.l.W0(int) / f0.l.r1(int) | true / false |
| 账号等级数据源 | UpdateInfo 构造后改写 userLevel=2 | — |
| 本地包在线校验 | DexKit：使用串 support_ota_validate 的静态无参布尔方法；符号 f0.l.o1() | 仅两个调用点返回 false |
| 调用点一 | DexKit：串 installLocalLocked + (String, String) + void；符号 G.Q3 | — |
| 调用点二 | DexKit：串 onUncryptSuccess + (boolean, boolean)；符号 G.i1 | — |
| 授权结果兜底 | UpdateInfo.<init>(String, Context) 后 authResult=-1 改 0 | — |

userLevel 统一改 2，同时满足 W0(<=3) 为真、r1(<=1) 为假，跨版本不依赖混淆方法。

## 解析规则

- DexKit 命中零个或多个都放弃并回退符号表，不盲取第一个。
- 同串 `installLocalLocked` 另见于 `G.k.C0(int, UpdateInfo, int)`，靠参数签名区分。
- 每次解析写日志：dexkit 命中 / 符号兜底 / 放弃，真机可直接看出落在哪一级。
- DexKit 原生句柄在解析完成后关闭。

## 本地包在线校验

对应提示「更新包验证失败：ROM包处于内测中，请确认已经登录有内测权限的小米账户」。
关闭后本地安装包不再请求服务器校验，直接走本地安装分支。
调用点限定在本地安装入口与解包完成回调，更新地址选择与重启失败分支不受影响。

## 已移除

- `com.android.updater.x.b()` 兜底：9.7.2 无该类（实际为 q0.x，抽象类且无 b()），从未生效。
