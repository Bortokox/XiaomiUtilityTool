package io.github.bortokox.xiaomiutilitytool.shell

import android.content.res.Configuration
import android.os.LocaleList
import java.lang.reflect.InvocationTargetException
import kotlin.system.exitProcess

/**
 * Command-line entry point, run through Shizuku as the shell user:
 *
 *     CLASSPATH=<this APK> app_process /system/bin io.github.bortokox.xiaomiutilitytool.shell.SystemLocaleTool pl-PL
 *
 * The shell user holds CHANGE_CONFIGURATION, and code started with app_process isn't subject to
 * hidden-API restrictions, so this can do what Settings → Languages does
 * (com.android.internal.app.LocalePicker.updateLocales) for any language, including ones the
 * ROM's own language list doesn't offer. The change is persistent (survives reboots).
 */
object SystemLocaleTool {
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val tags = args.firstOrNull()?.takeIf { it.isNotBlank() } ?: error("usage: SystemLocaleTool <BCP-47 tags, comma separated>")
            val locales = LocaleList.forLanguageTags(tags)
            require(!locales.isEmpty) { "invalid language tag: $tags" }

            val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
            val iam = Class.forName("android.app.IActivityManager")
            val config = Configuration()
            config.setLocales(locales)
            Configuration::class.java.getField("userSetLocale").setBoolean(config, true)

            val plain = runCatching { iam.getMethod("updatePersistentConfiguration", Configuration::class.java) }.getOrNull()
            if (plain != null) {
                plain.invoke(am, config)
            } else {
                iam.getMethod(
                    "updatePersistentConfigurationWithAttribution",
                    Configuration::class.java, String::class.java, String::class.java,
                ).invoke(am, config, "com.android.shell", null)
            }
            // Same as LocalePicker: let Settings backup know the locale changed.
            runCatching {
                Class.forName("android.app.backup.BackupManager")
                    .getMethod("dataChanged", String::class.java).invoke(null, "com.android.providers.settings")
            }
            println("OK ${locales.toLanguageTags()}")
            exitProcess(0)
        } catch (t: Throwable) {
            val cause = (t as? InvocationTargetException)?.targetException ?: t
            println("ERROR $cause")
            exitProcess(1)
        }
    }
}
