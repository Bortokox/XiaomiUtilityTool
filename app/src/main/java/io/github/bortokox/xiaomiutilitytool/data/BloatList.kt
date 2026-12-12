package io.github.bortokox.xiaomiutilitytool.data

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.App
import io.github.bortokox.xiaomiutilitytool.util.AppLanguage
import org.json.JSONObject
enum class Safety(@StringRes private val labelRes: Int, @StringRes private val helpRes: Int) {
    RECOMMENDED(R.string.safety_recommended, R.string.safety_recommended_help),
    ADVANCED(R.string.safety_advanced, R.string.safety_advanced_help),
    EXPERT(R.string.safety_expert, R.string.safety_expert_help),
    UNSAFE(R.string.safety_unsafe, R.string.safety_unsafe_help),
    ;

    val label: String get() = str(labelRes)
    val help: String get() = str(helpRes)
}

enum class Category(@StringRes private val labelRes: Int) {
    ADS(R.string.cat_ads),
    THIRD_PARTY(R.string.cat_third_party),
    XIAOMI_APPS(R.string.cat_xiaomi_apps),
    XIAOMI_SERVICES(R.string.cat_xiaomi_services),
    INPUT(R.string.cat_input),
    GAMING(R.string.cat_gaming),
    ;

    val label: String get() = str(labelRes)
}

data class BloatEntry(
    val pkg: String,
    val name: String,
    val category: Category,
    val safety: Safety,
    private val descriptionEn: String,
    private val descriptionPl: String? = null,
    private val impactEn: String? = null,
    private val impactPl: String? = null,
) {
    /** What the app is, in the app's current language. */
    val description: String get() = if (AppLanguage.isPolish()) descriptionPl ?: descriptionEn else descriptionEn

    /** What removing it causes, in the app's current language. */
    val impact: String? get() = if (AppLanguage.isPolish()) impactPl ?: impactEn else impactEn
}

/**
 * Curated list for Chinese (CN) MIUI / HyperOS builds, bundled as assets/bloatlist.json (the
 * same file as bloatlist.json in the repository, which [OnlineBloatList] downloads for updates).
 * Only packages actually present on the device are shown.
 */
object BloatList {
    private val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

    /** Parses a bloat list file: entries and extra protected packages. Throws on bad input. */
    fun parse(text: String): Pair<List<BloatEntry>, Set<String>> {
        val o = JSONObject(text)
        require(o.optString("format") == FORMAT) { "Not a bloat list" }
        val arr = o.getJSONArray("entries")
        val entries = (0 until arr.length()).mapNotNull { i ->
            val e = arr.getJSONObject(i)
            val pkg = e.optString("pkg")
            val cat = Category.entries.firstOrNull { it.name == e.optString("category") }
            val safety = Safety.entries.firstOrNull { it.name == e.optString("safety") }
            fun opt(k: String) = e.optString(k).takeIf { it.isNotBlank() }
            if (!pkgRe.matches(pkg) || cat == null || safety == null) null
            else BloatEntry(pkg, e.optString("name", pkg), cat, safety, e.optString("description"),
                opt("description_pl"), opt("impact"), opt("impact_pl"))
        }
        val prot = o.optJSONArray("protected")?.let { a ->
            (0 until a.length()).map { a.getString(it) }.filter { pkgRe.matches(it) }.toSet()
        }.orEmpty()
        return entries to prot
    }

    const val FORMAT = "xiaomi-utility-tool-bloatlist"

    val entries: List<BloatEntry> by lazy {
        runCatching {
            parse(App.instance.assets.open("bloatlist.json").bufferedReader().use { it.readText() }).first
        }.getOrDefault(emptyList())
    }

    private val builtinByPackage: Map<String, BloatEntry> by lazy { entries.associateBy { it.pkg } }

    /** Entries from the online list (see [OnlineBloatList]); they add to / override the built-in ones. */
    @Volatile private var remoteByPackage: Map<String, BloatEntry> = emptyMap()
    @Volatile private var remoteProtected: Set<String> = emptySet()

    val byPackage: Map<String, BloatEntry> get() = builtinByPackage + remoteByPackage

    /** Installs an online list. Protection can only be added, never removed. */
    fun applyRemote(entries: List<BloatEntry>, protectedPkgs: Set<String>) {
        remoteByPackage = entries.filter { it.pkg !in builtinProtected }.associateBy { it.pkg }
        remoteProtected = protectedPkgs
    }

    val protected: Set<String> get() = builtinProtected + remoteProtected

    /**
     * Packages that can soft-brick the phone (boot loop, no UI, no installer).
     * The app refuses to touch them, even from the "All apps" tab.
     */
    private val builtinProtected: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.shell",
        "com.android.providers.settings",
        "com.android.providers.telephony",
        "com.android.providers.media",
        "com.android.providers.contacts",
        "com.android.providers.downloads",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.android.inputdevices",
        "com.android.location.fused",
        "com.android.networkstack",
        "com.google.android.networkstack",
        "com.android.webview",
        "com.google.android.webview",
        "com.android.se",
        "com.miui.home",
        "com.miui.system",
        "com.miui.rom",
        "com.miui.core",
        "com.miui.securitycenter",
        "com.miui.securitycore",
        "com.lbe.security.miui",
        "com.xiaomi.misettings",
        "com.miui.systemui.plugin",
        "com.xiaomi.finddevice",
        "moe.shizuku.privileged.api",
        "io.github.bortokox.xiaomiutilitytool",
    )
}
