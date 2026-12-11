package io.github.bortokox.xiaomiutilitytool.shell

import android.os.IBinder
import android.util.Log
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.InvocationTargetException

/**
 * Talks to MIUI / HyperOS's "ProcessManager" system service, which owns the
 * "lock app in Recents" list (the padlock in the Recents screen).
 *
 * The call goes through Shizuku's binder wrapper, so the service sees the Shizuku
 * uid (2000 adb / 0 root) and its permission check (uid < 10000) passes.
 * The ROM's own stub class is used, so transaction codes always match the ROM.
 */
object MiuiProcessManager {
    private const val TAG = "XiaomiUtilityTool"
    private const val SERVICE = "ProcessManager"

    private fun service(): Any? {
        val raw: IBinder = SystemServiceHelper.getSystemService(SERVICE) ?: return null
        val binder = ShizukuBinderWrapper(raw)
        val asInterface = listOf(
            "miui.process.IProcessManager\$Stub",   // newer MIUI / HyperOS (AIDL)
            "miui.process.ProcessManagerNative",    // older MIUI
        ).firstNotNullOfOrNull { cls ->
            runCatching { Class.forName(cls).getMethod("asInterface", IBinder::class.java) }.getOrNull()
        } ?: return null
        return asInterface.invoke(null, binder)
    }

    /** null = API not available on this ROM. */
    fun isAvailable(): Boolean = runCatching { service() != null }.getOrDefault(false)

    /** Returns null on success, or an error message. */
    fun setLocked(pkg: String, userId: Int, locked: Boolean): String? = try {
        val svc = service() ?: return "ProcessManager service not found"
        val m = svc.javaClass.getMethod(
            "updateApplicationLockedState",
            String::class.java, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType,
        )
        m.invoke(svc, pkg, userId, locked)
        null
    } catch (t: Throwable) {
        val cause = (t as? InvocationTargetException)?.targetException ?: t
        Log.w(TAG, "setLocked failed", cause)
        cause.toString()
    }

    /** Locked packages for [userId], or null if the API isn't usable. */
    fun lockedApps(userId: Int): Set<String>? = try {
        val svc = service()
        if (svc == null) {
            null
        } else {
            val m = svc.javaClass.getMethod("getLockedApplication", Int::class.javaPrimitiveType)
            @Suppress("UNCHECKED_CAST")
            (m.invoke(svc, userId) as? List<String>)?.toSet() ?: emptySet()
        }
    } catch (t: Throwable) {
        Log.w(TAG, "getLockedApplication failed", t)
        null
    }
}
