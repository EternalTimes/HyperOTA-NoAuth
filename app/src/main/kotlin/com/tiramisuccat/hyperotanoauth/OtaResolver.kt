// SPDX-License-Identifier: AGPL-3.0-only
// 完整许可见仓库根目录 LICENSE。

package com.tiramisuccat.hyperotanoauth

import android.util.Log
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.StringMatchType
import java.lang.reflect.Method

/**
 * 定位混淆成员。
 *
 * 顺序：DexKit 按特征串定位 → 内置符号表兜底（9.7.2）→ 放弃并记录。
 * 每一级都写日志，真机上可直接看出解析落在哪一级。
 */
internal class OtaResolver(
    private val classLoader: ClassLoader,
    private val log: (Int, String) -> Unit
) {

    private var bridge: DexKitBridge? = null
    private var bridgeFailed = false

    private fun bridge(): DexKitBridge? {
        if (bridge != null || bridgeFailed) return bridge
        bridge = try {
            DexKitBridge.create(classLoader, false)
        } catch (t: Throwable) {
            bridgeFailed = true
            log(Log.WARN, "dexkit init failed: " + t.javaClass.simpleName + " " + t.message)
            null
        }
        if (bridge != null) log(Log.INFO, "dexkit ready")
        return bridge
    }

    /** DexKit 查询；命中零个或多个都返回 null，交由符号表兜底，避免误钩。 */
    private fun find(what: String, query: DexKitBridge.() -> List<Method>): Method? {
        val b = bridge() ?: return null
        return try {
            val list = b.query()
            when {
                list.isEmpty() -> {
                    log(Log.WARN, what + ": dexkit 0 命中")
                    null
                }
                list.size > 1 -> {
                    log(Log.WARN, what + ": dexkit 命中 " + list.size + " 个，放弃（需收紧特征）")
                    null
                }
                else -> {
                    log(Log.INFO, what + ": dexkit 命中 " + describe(list[0]))
                    list[0]
                }
            }
        } catch (t: Throwable) {
            log(Log.WARN, what + ": dexkit 查询失败 " + t.javaClass.simpleName + " " + t.message)
            null
        }
    }

    /** 符号表兜底。 */
    private fun symbol(what: String, className: String, methodName: String, vararg params: Class<*>): Method? =
        try {
            val m = Class.forName(className, false, classLoader).getDeclaredMethod(methodName, *params)
            log(Log.INFO, what + ": 符号兜底命中 " + describe(m))
            m
        } catch (t: Throwable) {
            log(Log.WARN, what + ": 符号兜底失败 " + className + "#" + methodName + " (" + t.javaClass.simpleName + ")")
            null
        }

    private fun describe(m: Method): String =
        m.declaringClass.name + "#" + m.name + "(" + m.parameterTypes.joinToString(",") { it.simpleName } + ")"

    /** 本地包在线校验开关：读取 support_ota_validate 的静态无参布尔方法。 */
    fun resolveOtaValidate(): Method? =
        find("otaValidate") {
            findMethod {
                matcher {
                    addUsingString("support_ota_validate", StringMatchType.Contains)
                    returnType = "boolean"
                    paramCount = 0
                }
            }.mapNotNull { runCatching { it.getMethodInstance(classLoader) }.getOrNull() }
        } ?: symbol("otaValidate", "f0.l", "o1")

    /** 本地安装入口：日志串 installLocalLocked。 */
    fun resolveLocalInstallEntry(): Method? =
        find("localInstallEntry") {
            findMethod {
                matcher {
                    // G.Q3(String, String)；同串另见于 G.k.C0(int, UpdateInfo, int)，靠参数签名区分
                    addUsingString("installLocalLocked", StringMatchType.Contains)
                    paramTypes("java.lang.String", "java.lang.String")
                    returnType = "void"
                }
            }.mapNotNull { runCatching { it.getMethodInstance(classLoader) }.getOrNull() }
        } ?: symbol("localInstallEntry", "com.android.updater.G", "Q3", String::class.java, String::class.java)

    /** 解包完成回调：日志串 onUncryptSuccess。 */
    fun resolveUncryptSuccess(): Method? =
        find("uncryptSuccess") {
            findMethod {
                matcher {
                    addUsingString("onUncryptSuccess", StringMatchType.Contains)
                    paramTypes("boolean", "boolean")
                }
            }.mapNotNull { runCatching { it.getMethodInstance(classLoader) }.getOrNull() }
        } ?: symbol(
            "uncryptSuccess",
            "com.android.updater.G",
            "i1",
            java.lang.Boolean.TYPE,
            java.lang.Boolean.TYPE
        )

    fun close() {
        try {
            bridge?.close()
        } catch (t: Throwable) {
            log(Log.WARN, "dexkit close failed: " + t.javaClass.simpleName)
        }
        bridge = null
    }
}
