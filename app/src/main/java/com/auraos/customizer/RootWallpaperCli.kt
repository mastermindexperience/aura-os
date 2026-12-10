package com.auraos.customizer

import android.content.ComponentName
import android.os.Bundle
import android.os.IBinder

/**
 * Executed as root (uid=0) via `app_process` so `TendiesWallpaperService`
 * can be bound silently on BOTH Home Screen (FLAG_SYSTEM=1) and Lockscreen (FLAG_LOCK=2).
 */
object RootWallpaperCli {
    @JvmStatic
    fun main(args: Array<String>) {
        if (args.firstOrNull() == "--list") {
            dumpWallpaperMethods()
            return
        }
        val pkg = args.getOrNull(0) ?: "com.auraos.customizer"
        val cls = args.getOrNull(1) ?: "com.auraos.customizer.TendiesWallpaperService"
        val component = ComponentName(pkg, cls)

        try {
            val wm = getIWallpaperManager() ?: run {
                System.err.println("NO_WALLPAPER_BINDER")
                kotlin.system.exitProcess(2)
            }

            // Prefer multi-display / withFlags / withDescription methods that accept `which`
            val candidates = wm.javaClass.methods
                .filter { it.name.startsWith("setWallpaperComponent") }
                .sortedByDescending { it.parameterCount }

            for (m in candidates) {
                System.err.println("CANDIDATE:${m.name}(${m.parameterTypes.joinToString { it.simpleName }})")
            }

            // Try setting BOTH (which=3), and fallback to setting 1 and 2 separately if needed
            for (m in candidates) {
                if (invokeCandidate(wm, m, component, whichFlag = 3)) {
                    println("WALLPAPER_SET_OK:${m.name}(which=3)")
                    return
                }
            }
            kotlin.system.exitProcess(3)
        } catch (e: Throwable) {
            System.err.println("ERR:${e.message}")
            kotlin.system.exitProcess(1)
        }
    }

    private fun invokeCandidate(
        wm: Any,
        m: java.lang.reflect.Method,
        component: ComponentName,
        whichFlag: Int
    ): Boolean {
        val params = m.parameterTypes
        val baseArgs = arrayOfNulls<Any>(params.size)
        val intIndices = mutableListOf<Int>()

        for (i in params.indices) {
            val pt = params[i]
            when {
                pt == ComponentName::class.java -> baseArgs[i] = component
                pt == String::class.java -> baseArgs[i] = "com.android.shell"
                pt == Bundle::class.java -> baseArgs[i] = Bundle()
                pt == Boolean::class.javaPrimitiveType || pt == Boolean::class.javaObjectType -> baseArgs[i] = false
                pt == Int::class.javaPrimitiveType || pt == Int::class.javaObjectType -> intIndices.add(i)
                pt.name == "android.app.wallpaper.WallpaperDescription" -> {
                    val desc = buildWallpaperDescription(component) ?: return false
                    baseArgs[i] = desc
                }
                else -> return false
            }
        }

        // Skip single-arg setWallpaperComponent(ComponentName) if lockscreen still needs which
        if (m.name == "setWallpaperComponent" && params.size == 1) {
            return false
        }

        val intAssignments: List<IntArray> = when (intIndices.size) {
            0 -> listOf(intArrayOf())
            1 -> listOf(intArrayOf(whichFlag), intArrayOf(0))
            2 -> listOf(intArrayOf(whichFlag, 0), intArrayOf(0, whichFlag))
            else -> return false
        }

        val strIndices = params.indices.filter { params[it] == String::class.java }
        val pkgCandidates = if (strIndices.isEmpty()) listOf("") else listOf("android", "root", "com.android.shell")

        for (callingPkg in pkgCandidates) {
            for (vals in intAssignments) {
                val callArgs = baseArgs.copyOf()
                for (si in strIndices) callArgs[si] = callingPkg
                for (k in intIndices.indices) {
                    callArgs[intIndices[k]] = vals[k]
                }
                try {
                    val res = m.invoke(wm, *callArgs)
                    if (res is Boolean && !res) continue
                    return true
                } catch (t: Throwable) {
                    System.err.println("TRY_${m.name}($callingPkg):${t.cause?.message ?: t.message}")
                }
            }
        }
        return false
    }

    private fun buildWallpaperDescription(component: ComponentName): Any? {
        return try {
            val builderCls = Class.forName("android.app.wallpaper.WallpaperDescription\$Builder")
            val builder = builderCls.getConstructor().newInstance()
            val setComp = builderCls.methods.firstOrNull { it.name == "setComponent" && it.parameterCount == 1 }
            setComp?.invoke(builder, component)
            builderCls.getMethod("build").invoke(builder)
        } catch (_: Throwable) {
            null
        }
    }

    private fun getIWallpaperManager(): Any? {
        val sm = Class.forName("android.os.ServiceManager")
        val getService = sm.getMethod("getService", String::class.java)
        val binder = getService.invoke(null, "wallpaper") as? IBinder ?: return null
        val stubClass = Class.forName("android.app.IWallpaperManager\$Stub")
        val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
        return asInterface.invoke(null, binder)
    }

    private fun dumpWallpaperMethods() {
        val wm = getIWallpaperManager() ?: return
        wm.javaClass.methods
            .filter { it.name.contains("Wallpaper", ignoreCase = true) }
            .sortedBy { it.name }
            .forEach { m ->
                println("${m.name}(${m.parameterTypes.joinToString { it.simpleName }})")
            }
    }
}
