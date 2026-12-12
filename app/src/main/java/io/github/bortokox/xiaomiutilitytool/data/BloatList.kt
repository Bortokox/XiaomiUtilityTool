package io.github.bortokox.xiaomiutilitytool.data

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.util.str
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
    val description: String,
    val category: Category,
    val safety: Safety,
)

/**
 * Curated list for Chinese (CN) MIUI / HyperOS builds.
 * Only packages actually present on the device are shown, so entries that
 * don't exist on a given model/version are simply ignored.
 */
object BloatList {
    private fun e(pkg: String, name: String, desc: String, cat: Category, s: Safety) =
        BloatEntry(pkg, name, desc, cat, s)

    private val R = Safety.RECOMMENDED
    private val A = Safety.ADVANCED
    private val X = Safety.EXPERT
    private val U = Safety.UNSAFE

    val entries: List<BloatEntry> = listOf(
        // ---------- Ads & analytics ----------
        e("com.miui.analytics", "MIUI Analytics", "Usage data collection and reporting.", Category.ADS, R),
        e("com.miui.systemAdSolution", "MSA (system ads)", "Serves ads inside system apps, splash ads.", Category.ADS, R),
        e("com.xiaomi.ab", "Xiaomi A/B testing", "Remote feature experiments / telemetry.", Category.ADS, R),
        e("com.miui.daemon", "MIUI Daemon", "Background performance and usage statistics collector.", Category.ADS, A),
        e("com.miui.bugreport", "Bug report", "Feedback and log uploader.", Category.ADS, R),
        e("com.miui.miservice", "Services & feedback", "Support center and feedback app.", Category.ADS, R),
        e("com.miui.hybrid", "Quick Apps", "Mini-app (快应用) runtime, often used to push promoted content.", Category.ADS, R),
        e("com.miui.hybrid.accessory", "Quick Apps accessory", "Companion of Quick Apps.", Category.ADS, R),
        e("com.miui.contentextension", "Taplus", "Long-press content recognition / suggestions.", Category.ADS, R),
        e("com.miui.newhome", "Content center", "News feed on the home screen.", Category.ADS, R),
        e("com.miui.personalassistant", "App vault", "Left-of-home-screen card feed.", Category.ADS, A),
        e("com.miui.thirdappassistant", "3rd-party app assistant", "Recommends / tracks third-party app usage.", Category.ADS, R),
        e("com.xiaomi.mirecycle", "Mi Recycle", "Phone trade-in service.", Category.ADS, R),
        e("com.miui.yellowpage", "Yellow pages", "Business directory and caller ID in Dialer (CN).", Category.ADS, A),

        // ---------- Preinstalled 3rd-party apps ----------
        e("com.taobao.taobao", "Taobao", "Shopping app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.jingdong.app.mall", "JD.com", "Shopping app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.xunmeng.pinduoduo", "Pinduoduo", "Shopping app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.taobao.idlefish", "Xianyu", "Second-hand marketplace (preinstalled).", Category.THIRD_PARTY, R),
        e("com.ss.android.ugc.aweme", "Douyin", "Short video app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.smile.gifmaker", "Kuaishou", "Short video app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.ss.android.article.news", "Toutiao", "News app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.dragon.read", "Fanqie Novel", "Reading app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.sina.weibo", "Weibo", "Social app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.zhihu.android", "Zhihu", "Q&A app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.baidu.searchbox", "Baidu", "Search app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.UCMobile", "UC Browser", "Browser (preinstalled).", Category.THIRD_PARTY, R),
        e("com.tencent.qqlive", "Tencent Video", "Video app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.qiyi.video", "iQIYI", "Video app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.youku.phone", "Youku", "Video app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.tencent.qqmusic", "QQ Music", "Music app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.netease.cloudmusic", "NetEase Music", "Music app (preinstalled).", Category.THIRD_PARTY, R),
        e("com.autonavi.minimap", "Amap", "Maps app (preinstalled).", Category.THIRD_PARTY, A),
        e("com.baidu.BaiduMap", "Baidu Maps", "Maps app (preinstalled).", Category.THIRD_PARTY, A),
        e("com.eg.android.AlipayGphone", "Alipay", "Payments. Keep if you use it.", Category.THIRD_PARTY, A),
        e("com.tencent.mm", "WeChat", "Messaging. Keep if you use it.", Category.THIRD_PARTY, A),
        e("com.tencent.mobileqq", "QQ", "Messaging (preinstalled).", Category.THIRD_PARTY, A),
        e("cn.wps.moffice_eng", "WPS Office", "Office suite (preinstalled).", Category.THIRD_PARTY, R),
        e("com.duokan.reader", "Duokan reader", "E-book store / reader.", Category.THIRD_PARTY, R),

        // ---------- Xiaomi apps ----------
        e("com.miui.video", "Mi Video", "Video player / streaming storefront.", Category.XIAOMI_APPS, A),
        e("com.miui.player", "Mi Music", "Music player / streaming storefront.", Category.XIAOMI_APPS, A),
        e("com.android.browser", "Mi Browser", "Xiaomi browser (CN). Install another browser first.", Category.XIAOMI_APPS, A),
        e("com.xiaomi.shop", "Xiaomi Mall", "Xiaomi online store.", Category.XIAOMI_APPS, R),
        e("com.xiaomi.youpin", "Xiaomi Youpin", "Xiaomi crowdfunding store.", Category.XIAOMI_APPS, R),
        e("com.xiaomi.vipaccount", "Xiaomi Community", "Forum / community app.", Category.XIAOMI_APPS, R),
        e("com.miui.voiceassist", "XiaoAi assistant", "Voice assistant.", Category.XIAOMI_APPS, A),
        e("com.xiaomi.aiasst.service", "AI call assistant", "AI call screening / answering.", Category.XIAOMI_APPS, A),
        e("com.xiaomi.aiasst.vision", "AI subtitles", "Live captions / AI vision.", Category.XIAOMI_APPS, A),
        e("com.miui.virtualsim", "Mi Mobile (virtual SIM)", "Travel data / virtual SIM service.", Category.XIAOMI_APPS, R),
        e("com.xiaomi.mibrain.speech", "Speech engine", "XiaoAi speech recognition engine.", Category.XIAOMI_APPS, A),
        e("com.miui.translation.kingsoft", "Translation (Kingsoft)", "Translation engine.", Category.XIAOMI_APPS, A),
        e("com.miui.translation.youdao", "Translation (Youdao)", "Translation engine.", Category.XIAOMI_APPS, A),
        e("com.miui.translation.xmcloud", "Translation (Xiaomi)", "Translation engine.", Category.XIAOMI_APPS, A),
        e("com.miui.translationservice", "Translation service", "Translation framework.", Category.XIAOMI_APPS, A),
        e("com.duokan.phone.remotecontroller", "Mi Remote", "IR remote control app.", Category.XIAOMI_APPS, A),
        e("com.mipay.wallet", "Mi Wallet", "Wallet / NFC transit cards. Keep if you pay with NFC.", Category.XIAOMI_APPS, A),
        e("com.miui.nextpay", "Mi Pay", "Payment service. Keep if you pay with NFC.", Category.XIAOMI_APPS, A),
        e("com.xiaomi.payment", "Mi Credit", "Payment / loan service.", Category.XIAOMI_APPS, A),
        e("com.miui.huanji", "Mi Mover", "Phone-to-phone data transfer.", Category.XIAOMI_APPS, A),
        e("com.miui.fm", "FM Radio", "FM radio app.", Category.XIAOMI_APPS, A),
        e("com.miui.compass", "Compass", "Compass app.", Category.XIAOMI_APPS, A),
        e("com.miui.weather2", "Weather", "Weather app (also feeds weather widgets).", Category.XIAOMI_APPS, A),
        e("com.android.email", "Email", "Xiaomi email client.", Category.XIAOMI_APPS, A),
        e("com.miui.notes", "Notes", "Notes app. Back up your notes first.", Category.XIAOMI_APPS, A),
        e("com.miui.screenrecorder", "Screen recorder", "Screen recording app.", Category.XIAOMI_APPS, A),
        e("com.xiaomi.scanner", "Scanner", "QR / document scanner.", Category.XIAOMI_APPS, A),
        e("com.miui.calculator", "Calculator", "Calculator app.", Category.XIAOMI_APPS, A),
        e("com.miui.carlink", "CarWith", "Car connectivity.", Category.XIAOMI_APPS, A),
        e("com.miui.touchassistant", "Quick ball", "Floating quick-ball shortcut.", Category.XIAOMI_APPS, A),
        e("com.miui.cleaner", "Cleaner", "Junk cleaner (HyperOS standalone).", Category.XIAOMI_APPS, A),
        e("com.miui.newmidrive", "Xiaomi Cloud Drive", "Cloud storage app.", Category.XIAOMI_APPS, A),
        e("com.xiaomi.smarthome", "Mi Home", "Smart home app (preinstalled).", Category.XIAOMI_APPS, A),

        // ---------- Keyboards ----------
        e("com.baidu.input_mi", "Baidu IME (Xiaomi)", "Keyboard. Install another keyboard first!", Category.INPUT, A),
        e("com.sohu.inputmethod.sogou.xiaomi", "Sogou IME (Xiaomi)", "Keyboard. Install another keyboard first!", Category.INPUT, A),
        e("com.iflytek.inputmethod.miui", "iFlytek IME (Xiaomi)", "Keyboard. Install another keyboard first!", Category.INPUT, A),

        // ---------- Gaming ----------
        e("com.xiaomi.gamecenter", "Game Center", "Xiaomi game store.", Category.GAMING, R),
        e("com.xiaomi.gamecenter.sdk.service", "Game Center SDK", "Login / payment service for Xiaomi game builds.", Category.GAMING, A),
        e("com.xiaomi.migameservice", "Game service", "Game turbo helper service.", Category.GAMING, A),
        e("com.xiaomi.joyose", "Joyose", "Cloud tuning / thermal & game profiles. Removing may affect performance or heat.", Category.GAMING, X),

        // ---------- Xiaomi services ----------
        e("com.xiaomi.market", "GetApps / App Store", "Xiaomi app store. Also updates some system apps on CN ROM.", Category.XIAOMI_SERVICES, X),
        e("com.miui.cloudbackup", "Cloud backup", "Xiaomi Cloud backup.", Category.XIAOMI_SERVICES, A),
        e("com.miui.cloudservice", "Xiaomi Cloud", "Cloud sync, Find Device. Removing disables Find Device.", Category.XIAOMI_SERVICES, X),
        e("com.xiaomi.micloud.sdk", "Cloud SDK", "Support library for Xiaomi Cloud.", Category.XIAOMI_SERVICES, X),
        e("com.milink.service", "Cast / MiLink", "Screen casting & device interconnect.", Category.XIAOMI_SERVICES, A),
        e("com.xiaomi.mi_connect_service", "Mi Connect", "Xiaomi interconnectivity (share, continuity).", Category.XIAOMI_SERVICES, X),
        e("com.miui.securityadd", "Security add-on", "Extra modules of the Security app.", Category.XIAOMI_SERVICES, X),
        e("com.miui.audiomonitor", "Audio monitor", "Audio usage monitoring.", Category.XIAOMI_SERVICES, X),
        e("com.xiaomi.xmsf", "Xiaomi Service Framework", "Mi Push. On CN ROMs most apps deliver notifications through it.", Category.XIAOMI_SERVICES, U),
        e("com.xiaomi.account", "Xiaomi Account", "Account system. Breaks cloud, themes, store and more.", Category.XIAOMI_SERVICES, U),
        e("com.miui.powerkeeper", "Battery & performance", "Power management. Removal can cause drain or crashes.", Category.XIAOMI_SERVICES, U),
        e("com.miui.guardprovider", "Guard provider", "Security scan provider used by Security app.", Category.XIAOMI_SERVICES, U),
    )

    private val builtinByPackage: Map<String, BloatEntry> = entries.associateBy { it.pkg }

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
