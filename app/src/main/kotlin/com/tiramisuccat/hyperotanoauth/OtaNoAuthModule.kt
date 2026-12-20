package com.tiramisuccat.hyperotanoauth

import android.content.Context
import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.lang.reflect.Field

/**
 * 移除 com.android.updater（HyperOS 系统更新）的 OTA 权限校验。
 *
 * 符号取自 9.7.2 实包 DEX 的真实名称。
 * 两层拦截：框架侧数据源 + 应用侧判定点，任一层生效即可放行。
 */
class OtaNoAuthModule : XposedModule() {

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        val process = param.processName
        val framework = frameworkName + "(" + frameworkVersionCode + ")"
        log(Log.INFO, TAG, "loaded: process=" + process + " framework=" + framework + " api=" + apiVersion)
    }

    override fun onPackageReady(param: PackageReadyParam) {
        val cl = param.classLoader
        if (!isUpdater(cl)) {
            log(Log.WARN, TAG, "skip: classloader is not com.android.updater")
            return
        }
        log(Log.INFO, TAG, "hooking com.android.updater")
        // 第一层：框架侧数据源
        hookDevicePolicySource(cl)
        hookRestrictionSource(cl)
        hookPolicyPrefs(cl)
        hookAuthResultJson(cl)
        // 第二层：应用侧判定点
        hookSystemUpdatePolicy(cl)
        hookEnterpriseRestriction(cl)
        hookUserLevel(cl)
        hookOtaValidate(cl)
        hookUpdateInfoConstructors(cl)
        hookCheckResult(cl)
    }

    private fun isUpdater(cl: ClassLoader): Boolean = try {
        Class.forName("com.android.updater.UpdateInfo", false, cl) != null
    } catch (t: Throwable) {
        false
    }

    /** 策略源：返回 null 即无冻结期、无策略类型、无安装窗口。 */
    private fun hookDevicePolicySource(cl: ClassLoader) = guard("DevicePolicyManager") {
        val dpm = Class.forName("android.app.admin.DevicePolicyManager", false, cl)
        hook(dpm.getDeclaredMethod("getSystemUpdatePolicy")).intercept { null }
    }

    /** 企业策略源：disallow_system_update。 */
    private fun hookRestrictionSource(cl: ClassLoader) = guard("RestrictionsHelper") {
        val helper = Class.forName("com.miui.enterprise.RestrictionsHelper", false, cl)
        val m = helper.getDeclaredMethod("hasRestriction", Context::class.java, String::class.java)
        hook(m).intercept { false }
    }

    /** 兜底：清掉已落盘的策略值，避免旧值在重新写回前生效。 */
    private fun hookPolicyPrefs(cl: ClassLoader) = guard("SharedPreferencesImpl") {
        val sp = Class.forName("android.app.SharedPreferencesImpl", false, cl)
        hook(sp.getDeclaredMethod("getInt", String::class.java, Int::class.javaPrimitiveType))
            .intercept { chain ->
                if (chain.getArg(0) == KEY_POLICY_TYPE) NO_POLICY else chain.proceed()
            }
        hook(sp.getDeclaredMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType))
            .intercept { chain ->
                val key = chain.getArg(0)
                if (key == KEY_POSTPONED || key == KEY_FREEZE) false else chain.proceed()
            }
    }

    /** 服务端授权结果：AuthResult = -1 即权限校验失败。 */
    private fun hookAuthResultJson(cl: ClassLoader) = guard("JSONObject") {
        val json = Class.forName("org.json.JSONObject", false, cl)
        hook(json.getDeclaredMethod("optInt", String::class.java, Int::class.javaPrimitiveType))
            .intercept { chain ->
                if (chain.getArg(0) == KEY_AUTH_RESULT) AUTH_OK else chain.proceed()
            }
        hook(json.getDeclaredMethod("optInt", String::class.java))
            .intercept { chain ->
                if (chain.getArg(0) == KEY_AUTH_RESULT) AUTH_OK else chain.proceed()
            }
    }

    /** q0.D：DevicePolicyManager 系统更新策略判定。 */
    private fun hookSystemUpdatePolicy(cl: ClassLoader) = guard("q0.D") {
        val d = Class.forName("q0.D", false, cl)
        // 冻结期：命中即整应用退出
        hook(d.getDeclaredMethod("c", Context::class.java)).intercept { false }
        // 策略类型：1 / 2 / (3 且延期) 拦截下载与重启
        hook(d.getDeclaredMethod("e", Context::class.java)).intercept { NO_POLICY }
        // 延期判定
        hook(d.getDeclaredMethod("d", Context::class.java, String::class.java)).intercept { false }
        // 安装窗口
        hook(d.getDeclaredMethod("b", Context::class.java)).intercept { true }
    }

    /** q0.f：企业策略判定，命中则完全不检查更新。 */
    private fun hookEnterpriseRestriction(cl: ClassLoader) = guard("q0.f") {
        val f = Class.forName("q0.f", false, cl)
        hook(f.getDeclaredMethod("g", Context::class.java)).intercept { false }
    }

    /** f0.l：账号权限等级。W0(<=3) 为有权限，r1(<=1) 为内测需二次确认。 */
    private fun hookUserLevel(cl: ClassLoader) = guard("f0.l") {
        val l = Class.forName("f0.l", false, cl)
        hook(l.getDeclaredMethod("W0", Int::class.javaPrimitiveType)).intercept { true }
        hook(l.getDeclaredMethod("r1", Int::class.javaPrimitiveType)).intercept { false }
    }

    /**
     * f0.l.o1()：设备特性 support_ota_validate。
     * 开启时本地安装包必须先过服务器校验，服务器不返回 PkgRom 即报「更新包验证失败」。
     * 仅在本地安装入口 G.Q3 与解包完成 G.i1 处关闭；
     * 其余调用点（更新地址选择、重启失败分支）保持原值。
     */
    private fun hookOtaValidate(cl: ClassLoader) = guard("f0.l.o1") {
        val g = Class.forName(UPDATER_G, false, cl)
        // 防止调用点被内联后栈帧消失
        deoptimize(g.getDeclaredMethod("Q3", String::class.java, String::class.java))
        deoptimize(g.getDeclaredMethod("i1", Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType))
        val l = Class.forName("f0.l", false, cl)
        hook(l.getDeclaredMethod("o1")).intercept { chain ->
            if (calledFrom(UPDATER_G, "Q3") || calledFrom(UPDATER_G, "i1")) false else chain.proceed()
        }
    }

    private fun calledFrom(className: String, methodName: String): Boolean {
        for (frame in Thread.currentThread().stackTrace) {
            if (frame.className == className && frame.methodName == methodName) return true
        }
        return false
    }

    /** 构造兜底：JSON 路径被内联时，authResult 仍不为 -1。 */
    private fun hookUpdateInfoConstructors(cl: ClassLoader) {
        for (name in arrayOf("com.android.updater.UpdateInfo", "com.android.updater.common.models.UpdateInfo")) {
            try {
                val c = Class.forName(name, false, cl)
                val ctor = c.getDeclaredConstructor(String::class.java, Context::class.java)
                deoptimize(ctor)
                hook(ctor).intercept { chain ->
                    val result = chain.proceed()
                    val self = chain.getThisObject() ?: result
                    if (self != null) clearAuthFailed(self)
                    result
                }
                log(Log.INFO, TAG, name + " constructor hooked")
            } catch (t: Throwable) {
                log(Log.WARN, TAG, name + " constructor skipped: " + t.javaClass.simpleName)
            }
        }
    }

    /** 兜底：Parcel 等非 JSON 路径产生的 authResult = -1。 */
    private fun hookCheckResult(cl: ClassLoader) = guard("com.android.updater.x") {
        val x = Class.forName("com.android.updater.x", false, cl)
        hook(x.getDeclaredMethod("b")).intercept { chain ->
            val info = chain.proceed()
            if (info != null) clearAuthFailed(info)
            info
        }
    }

    private fun clearAuthFailed(info: Any) {
        var c: Class<*>? = info.javaClass
        while (c != null) {
            val field: Field? = try {
                c.getDeclaredField("authResult")
            } catch (e: NoSuchFieldException) {
                null
            }
            if (field != null) {
                field.isAccessible = true
                if (field.getInt(info) == AUTH_FAILED) field.setInt(info, AUTH_OK)
                return
            }
            c = c.superclass
        }
    }

    private inline fun guard(what: String, block: () -> Unit) {
        try {
            block()
            log(Log.INFO, TAG, what + " hooked")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, what + " hook failed", t)
        }
    }

    private companion object {
        const val TAG = "HyperOtaNoAuth"
        const val UPDATER_G = "com.android.updater.G"
        const val NO_POLICY = -2
        const val AUTH_OK = 0
        const val AUTH_FAILED = -1
        const val KEY_POLICY_TYPE = "systemUpdatePolicyType"
        const val KEY_POSTPONED = "isPostponed"
        const val KEY_FREEZE = "isFreeze"
        const val KEY_AUTH_RESULT = "AuthResult"
    }
}
