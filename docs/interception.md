# 拦截点

符号名取自 com.android.updater 9.7.2。

## 第一层：框架侧数据源

| 拦截 | 位置 | 返回 |
| --- | --- | --- |
| 系统更新策略 | DevicePolicyManager.getSystemUpdatePolicy() | null |
| 企业策略 | com.miui.enterprise.RestrictionsHelper.hasRestriction() | false |
| 残留策略值 | SharedPreferencesImpl.getInt / getBoolean | systemUpdatePolicyType=-2，isPostponed / isFreeze=false |
| 服务端授权结果 | org.json.JSONObject.optInt("AuthResult") | 0 |

## 第二层：应用侧判定点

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

## 本地包在线校验

对应提示「更新包验证失败：ROM包处于内测中，请确认已经登录有内测权限的小米账户」。
关闭后本地安装包不再请求服务器校验，直接走本地安装分支。
调用点限定在 G.Q3 与 G.i1，更新地址选择与重启失败分支不受影响。
