// SPDX-License-Identifier: AGPL-3.0-only
// 完整许可见仓库根目录 LICENSE。

package com.tiramisuccat.hyperotanoauth

import android.content.Context
import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * 移除 com.android.updater（HyperOS 系统更新）的 OTA 权限校验。
 *
 * 第一层拦框架侧数据源，跨版本稳定。
 * 第二层拦应用侧判定点，混淆成员由 OtaResolver 定位（DexKit 特征串 → 符号表兜底）。
 * 任一层生效即可放行；解析失败只降级并写日志，不静默。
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

        // 混淆成员一次性解析，解析完释放 DexKit 原生句柄
        val resolver = OtaResolver(cl) { level, msg -> log(level, TAG, msg) }
        val otaValidate = resolver.resolveOtaValidate()
        val installEntry = resolver.resolveLocalInstallEntry()
        val uncryptSuccess = resolver.resolveUncryptSuccess()
        resolver.close()

        // 第一层：框架侧数据源
        hookDevicePolicySource(cl)
        hookRestrictionSource(cl)
        hookPolicyPrefs(cl)
        hookAuthResultJson(cl)
        // 第二层：应用侧判定点
        hookSystemUpdatePolicy(cl)
        hookEnterpriseRestriction(cl)
        hookUserLevel(cl)
        hookOtaValidate(otaValidate, listOfNotNull(installEntry, uncryptSuccess))
        hookUpdateInfoConstructors(cl)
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

    /** q0.D：DevicePolicyManager 系统更新策略判定。符号随版本变化，失效只降级。 */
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

    /** q0.f：企业策略判定，命中则完全不检查更新。符号随版本变化，失效只降级。 */
    private fun hookEnterpriseRestriction(cl: ClassLoader) = guard("q0.f") {
        val f = Class.forName("q0.f", false, cl)
        hook(f.getDeclaredMethod("g", Context::class.java)).intercept { false }
    }

    /**
     * f0.l 账号权限等级。W0(<=3) 为有权限，r1(<=1) 为内测需二次确认。
     * 跨版本主要靠 UpdateInfo.userLevel 改写（字段名未混淆），此处为 9.7.2 符号兜底。
     */
    private fun hookUserLevel(cl: ClassLoader) = guard("f0.l") {
        val l = Class.forName("f0.l", false, cl)
        hook(l.getDeclaredMethod("W0", Int::class.javaPrimitiveType)).intercept { true }
        hook(l.getDeclaredMethod("r1", Int::class.javaPrimitiveType)).intercept { false }
    }

    /**
     * 本地包在线校验开关。
     * 开启时本地安装包必须先过服务器校验，服务器不返回 PkgRom 即报「更新包验证失败」。
     * 仅在本地安装入口与解包完成回调两个调用点返回 false；
     * 其余调用点（更新地址选择、重启失败分支）保持原值。
     */
    private fun hookOtaValidate(otaValidate: Method?, callSites: List<Method>) = guard("otaValidate") {
        if (otaValidate == null) throw IllegalStateException("support_ota_validate 判定方法未定位")
        if (callSites.isEmpty()) throw IllegalStateException("本地安装调用点未定位")
        val sites = callSites.map { it.declaringClass.name + "#" + it.name }
        callSites.forEach { deoptimize(it) }
        log(Log.INFO, TAG, "otaValidate sites=" + sites.joinToString())
        hook(otaValidate).intercept { chain ->
            if (calledFromAny(sites)) false else chain.proceed()
        }
    }

    private fun calledFromAny(sites: List<String>): Boolean {
        for (frame in Thread.currentThread().stackTrace) {
            if (sites.contains(frame.className + "#" + frame.methodName)) return true
        }
        return false
    }

    /**
     * 解析兜底：构造完成后修正 authResult 与 userLevel。
     * authResult = -1 改 0；userLevel 统一改 2，同时满足 W0(<=3) 为真、r1(<=1) 为假。
     */
    private fun hookUpdateInfoConstructors(cl: ClassLoader) {
        for (name in arrayOf("com.android.updater.UpdateInfo", "com.android.updater.common.models.UpdateInfo")) {
            try {
                val c = Class.forName(name, false, cl)
                val ctor = c.getDeclaredConstructor(String::class.java, Context::class.java)
                deoptimize(ctor)
                hook(ctor).intercept { chain ->
                    val result = chain.proceed()
                    val self = chain.getThisObject() ?: result
                    if (self != null) normalize(self)
                    result
                }
                log(Log.INFO, TAG, name + " constructor hooked")
            } catch (t: Throwable) {
                log(Log.WARN, TAG, name + " constructor skipped: " + t.javaClass.simpleName)
            }
        }
    }

    private fun normalize(info: Any) {
        setIntField(info, "authResult", AUTH_FAILED, AUTH_OK)
        setIntField(info, "userLevel", null, USER_LEVEL_OK)
    }

    /** 仅当字段存在且（未指定原值或原值命中）时写入。 */
    private fun setIntField(target: Any, name: String, from: Int?, to: Int) {
        var c: Class<*>? = target.javaClass
        while (c != null) {
            val field: Field? = try {
                c.getDeclaredField(name)
            } catch (e: NoSuchFieldException) {
                null
            }
            if (field != null && field.type == Int::class.javaPrimitiveType) {
                field.isAccessible = true
                if (from == null || field.getInt(target) == from) field.setInt(target, to)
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
        const val NO_POLICY = -2
        const val AUTH_OK = 0
        const val AUTH_FAILED = -1
        const val USER_LEVEL_OK = 2
        const val KEY_POLICY_TYPE = "systemUpdatePolicyType"
        const val KEY_POSTPONED = "isPostponed"
        const val KEY_FREEZE = "isFreeze"
        const val KEY_AUTH_RESULT = "AuthResult"
    }
}
