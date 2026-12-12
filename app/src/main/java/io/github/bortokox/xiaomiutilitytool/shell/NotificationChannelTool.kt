package io.github.bortokox.xiaomiutilitytool.shell

import android.app.NotificationChannel
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.lang.reflect.InvocationTargetException
import kotlin.system.exitProcess

/**
 * Command-line entry point, run through Shizuku as the shell user (like [SystemLocaleTool]):
 *
 *     app_process /system/bin ...NotificationChannelTool list <pkg>:<uid> ...
 *     app_process /system/bin ...NotificationChannelTool set <pkg>:<uid>:<importance>:<base64 channel id> ...
 *
 * Uses the notification service's methods for Settings / System UI
 * (getNotificationChannelsForPackage, updateNotificationChannelForPackage), which accept callers
 * holding STATUS_BAR_SERVICE, as the shell user does. `list` prints one JSON object per package,
 * `set` prints "OK <pkg> <base64 id>" or "FAIL <pkg> <base64 id> <reason>" per entry.
 */
object NotificationChannelTool {
    /** NotificationChannel.USER_LOCKED_IMPORTANCE: marks the importance as chosen by the user. */
    private const val USER_LOCKED_IMPORTANCE = 0x00000004

    private val nm: Any by lazy {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "notification")
        Class.forName("android.app.INotificationManager\$Stub")
            .getMethod("asInterface", android.os.IBinder::class.java).invoke(null, binder)!!
    }

    @Suppress("UNCHECKED_CAST")
    private fun channels(pkg: String, uid: Int): List<NotificationChannel> {
        val slice = nm.javaClass.getMethod(
            "getNotificationChannelsForPackage", String::class.java, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType,
        ).invoke(nm, pkg, uid, false) ?: return emptyList()
        return slice.javaClass.getMethod("getList").invoke(slice) as List<NotificationChannel>
    }

    private fun update(pkg: String, uid: Int, ch: NotificationChannel) {
        nm.javaClass.getMethod(
            "updateNotificationChannelForPackage", String::class.java, Int::class.javaPrimitiveType, NotificationChannel::class.java,
        ).invoke(nm, pkg, uid, ch)
    }

    private fun cause(t: Throwable): String =
        ((t as? InvocationTargetException)?.targetException ?: t).let { "${it.javaClass.simpleName}: ${it.message}" }
            .replace('\n', ' ')

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            when (args.firstOrNull()) {
                "list" -> args.drop(1).forEach { arg ->
                    val pkg = arg.substringBefore(':')
                    val o = JSONObject().put("pkg", pkg)
                    try {
                        val arr = JSONArray()
                        channels(pkg, arg.substringAfter(':').toInt()).forEach { c ->
                            arr.put(
                                JSONObject()
                                    .put("id", c.id)
                                    .put("name", c.name?.toString().orEmpty())
                                    .put("desc", c.description.orEmpty())
                                    .put("importance", c.importance)
                                    .put("group", c.group ?: JSONObject.NULL),
                            )
                        }
                        o.put("channels", arr)
                    } catch (t: Throwable) {
                        o.put("error", cause(t))
                    }
                    println(o.toString())
                }
                "set" -> args.drop(1).forEach { arg ->
                    val parts = arg.split(':')
                    val pkg = parts[0]
                    val id = String(Base64.decode(parts[3], Base64.URL_SAFE or Base64.NO_WRAP))
                    try {
                        val uid = parts[1].toInt()
                        val importance = parts[2].toInt()
                        val ch = channels(pkg, uid).firstOrNull { it.id == id } ?: error("channel not found")
                        ch.importance = importance
                        runCatching {
                            NotificationChannel::class.java.getMethod("lockFields", Int::class.javaPrimitiveType)
                                .invoke(ch, USER_LOCKED_IMPORTANCE)
                        }
                        update(pkg, uid, ch)
                        val now = channels(pkg, uid).firstOrNull { it.id == id }?.importance
                        if (now == importance) println("OK $pkg ${parts[3]}")
                        else println("FAIL $pkg ${parts[3]} the system kept importance $now (channel can't be changed)")
                    } catch (t: Throwable) {
                        println("FAIL $pkg ${parts[3]} ${cause(t)}")
                    }
                }
                else -> error("usage: NotificationChannelTool list|set ...")
            }
            exitProcess(0)
        } catch (t: Throwable) {
            println("ERROR ${cause(t)}")
            exitProcess(1)
        }
    }
}
