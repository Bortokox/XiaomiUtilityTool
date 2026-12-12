package io.github.bortokox.xiaomiutilitytool.data

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.util.str

/** How an ad source is switched off. */
enum class AdMethod {
    /** `pm uninstall -k --user`: the component only serves ads / collects data. */
    REMOVE,

    /** Firewall: the app is useful offline, but shows ads it downloads. */
    BLOCK_NET,
}

/**
 * One source of system ads or tracking on MIUI / HyperOS. [pkgs] lists the CN and global
 * variants; only those installed on the phone are touched.
 */
data class AdTarget(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val descRes: Int,
    val method: AdMethod,
    val pkgs: List<String>,
    /** Pre-selected: safe for everyone. */
    val recommended: Boolean,
) {
    val name: String get() = str(nameRes)
    val desc: String get() = str(descRes)
}

enum class AdState { OFF, ON, PARTIAL }

/** An [AdTarget] resolved against the phone's apps. */
data class AdItem(val target: AdTarget, val apps: List<AppItem>, val state: AdState)

/**
 * Ad killer: removes MIUI's ad and analytics components and blocks internet for system apps
 * that show downloaded ads. Uses the same actions as the Apps and Permissions tabs, so
 * everything can be undone there too (Removed tab, firewall).
 */
class AdBlocker(private val apps: AppRepository, private val firewall: FirewallRepository) {

    fun resolve(installed: List<AppItem>): List<AdItem> {
        val byPkg = installed.associateBy { it.pkg }
        val blocked = firewall.blocked
        return TARGETS.mapNotNull { t ->
            val found = t.pkgs.mapNotNull { byPkg[it] }
            if (found.isEmpty()) return@mapNotNull null
            val off = found.count { a ->
                when (t.method) {
                    AdMethod.REMOVE -> a.status != AppStatus.INSTALLED
                    AdMethod.BLOCK_NET -> a.pkg in blocked || a.status != AppStatus.INSTALLED
                }
            }
            AdItem(t, found, if (off == found.size) AdState.OFF else if (off == 0) AdState.ON else AdState.PARTIAL)
        }
    }

    /** [kill] = true switches the sources off, false brings them back. */
    suspend fun apply(items: List<AdItem>, kill: Boolean, onProgress: (Int, Int) -> Unit): List<ActionResult> {
        val steps = items.flatMap { i -> i.apps.map { i.target to it } }
        val out = ArrayList<ActionResult>()
        steps.forEachIndexed { n, (t, a) ->
            out += when (t.method) {
                AdMethod.REMOVE -> when {
                    kill && a.status != AppStatus.INSTALLED -> ActionResult(a.pkg, Action.REMOVE.verb, true, str(R.string.ad_already_off))
                    kill -> apps.apply(a, Action.REMOVE)
                    a.status == AppStatus.INSTALLED && !a.suspended -> ActionResult(a.pkg, Action.RESTORE.verb, true, str(R.string.already_enabled))
                    else -> apps.apply(a, Action.RESTORE)
                }
                AdMethod.BLOCK_NET -> when {
                    kill && a.status == AppStatus.REMOVED -> ActionResult(a.pkg, str(R.string.ad_block_net), true, str(R.string.ad_already_off))
                    else -> firewall.setBlocked(a.pkg, kill)
                }
            }.let { it.copy(action = "${t.name} · ${a.label}: ${it.action}") }
            onProgress(n + 1, steps.size)
        }
        return out
    }

    companion object {
        val TARGETS = listOf(
            AdTarget("msa", R.string.ad_msa, R.string.ad_msa_d, AdMethod.REMOVE,
                listOf("com.miui.systemAdSolution", "com.miui.msa.global"), true),
            AdTarget("analytics", R.string.ad_analytics, R.string.ad_analytics_d, AdMethod.REMOVE,
                listOf("com.miui.analytics", "com.miui.analytics.go", "com.xiaomi.ab"), true),
            AdTarget("feed", R.string.ad_feed, R.string.ad_feed_d, AdMethod.REMOVE,
                listOf("com.miui.newhome", "com.miui.contentextension", "com.miui.thirdappassistant"), true),
            AdTarget("quickapps", R.string.ad_quickapps, R.string.ad_quickapps_d, AdMethod.REMOVE,
                listOf("com.miui.hybrid", "com.miui.hybrid.accessory"), true),
            AdTarget("carousel", R.string.ad_carousel, R.string.ad_carousel_d, AdMethod.REMOVE,
                listOf("com.mfashiongallery.emag", "com.miui.android.fashiongallery"), true),
            AdTarget("feedback", R.string.ad_feedback, R.string.ad_feedback_d, AdMethod.REMOVE,
                listOf("com.miui.bugreport", "com.miui.miservice"), true),
            AdTarget("daemon", R.string.ad_daemon, R.string.ad_daemon_d, AdMethod.REMOVE,
                listOf("com.miui.daemon"), false),
            AdTarget("cleaner", R.string.ad_cleaner, R.string.ad_cleaner_d, AdMethod.BLOCK_NET,
                listOf("com.miui.cleanmaster"), true),
            AdTarget("files", R.string.ad_files, R.string.ad_files_d, AdMethod.BLOCK_NET,
                listOf("com.android.fileexplorer", "com.mi.android.globalFileexplorer"), false),
            AdTarget("music", R.string.ad_music, R.string.ad_music_d, AdMethod.BLOCK_NET,
                listOf("com.miui.player"), false),
            AdTarget("video", R.string.ad_video, R.string.ad_video_d, AdMethod.BLOCK_NET,
                listOf("com.miui.video", "com.miui.videoplayer"), false),
            AdTarget("themes", R.string.ad_themes, R.string.ad_themes_d, AdMethod.BLOCK_NET,
                listOf("com.android.thememanager"), false),
        )
    }
}
