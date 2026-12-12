package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import android.content.Intent
import android.net.Uri

/** A global app that does the job of a removed Chinese one. */
data class Alternative(val pkg: String, val name: String)

/** An app the user removed and the alternatives for it that aren't installed yet. */
data class Suggestion(val forPkg: String, val forName: String, val alternatives: List<Alternative>)

/** Maps Chinese / Xiaomi apps to global alternatives on Google Play. */
object Replacements {
    private val CHROME = Alternative("com.android.chrome", "Chrome")
    private val FIREFOX = Alternative("org.mozilla.firefox", "Firefox")
    private val GBOARD = Alternative("com.google.android.inputmethod.latin", "Gboard")
    private val SWIFTKEY = Alternative("com.touchtype.swiftkey", "Microsoft SwiftKey")
    private val VLC = Alternative("org.videolan.vlc", "VLC")
    private val YOUTUBE = Alternative("com.google.android.youtube", "YouTube")
    private val YT_MUSIC = Alternative("com.google.android.apps.youtube.music", "YouTube Music")
    private val SPOTIFY = Alternative("com.spotify.music", "Spotify")
    private val MAPS = Alternative("com.google.android.apps.maps", "Google Maps")
    private val GMAIL = Alternative("com.google.android.gm", "Gmail")
    private val KEEP = Alternative("com.google.android.keep", "Google Keep")
    private val CALCULATOR = Alternative("com.google.android.calculator", "Google Calculator")
    private val LENS = Alternative("com.google.ar.lens", "Google Lens")
    private val GOOGLE = Alternative("com.google.android.googlequicksearchbox", "Google")
    private val WALLET = Alternative("com.google.android.apps.walletnfcrel", "Google Wallet")
    private val ONE = Alternative("com.google.android.apps.subscriptions.red", "Google One")
    private val PHOTOS = Alternative("com.google.android.apps.photos", "Google Photos")
    private val DRIVE = Alternative("com.google.android.apps.docs", "Google Drive")
    private val DOCS = Alternative("com.google.android.apps.docs.editors.docs", "Google Docs")
    private val M365 = Alternative("com.microsoft.office.officehubrow", "Microsoft 365")
    private val TRANSLATE = Alternative("com.google.android.apps.translate", "Google Translate")
    private val BOOKS = Alternative("com.google.android.apps.books", "Google Play Books")
    private val TRANSCRIBE = Alternative("com.google.audio.hearing.visualization.accessibility.scribe", "Live Transcribe")
    private val TIKTOK = Alternative("com.zhiliaoapp.musically", "TikTok")
    private val NEWS = Alternative("com.google.android.apps.magazines", "Google News")
    private val PHONE = Alternative("com.google.android.dialer", "Phone by Google")
    private val AMAZON = Alternative("com.amazon.mShop.android.shopping", "Amazon")
    private val ALIEXPRESS = Alternative("com.alibaba.aliexpresshd", "AliExpress")
    private val WEATHER = Alternative("com.google.android.apps.weather", "Google Weather")
    private val RECORDER = Alternative("com.google.android.apps.recorder", "Recorder")
    private val FILES = Alternative("com.google.android.apps.nbu.files", "Files by Google")
    private val HOME = Alternative("com.google.android.apps.chromecast.app", "Google Home")
    private val ANDROID_AUTO = Alternative("com.google.android.projection.gearhead", "Android Auto")
    private val PLAY_GAMES = Alternative("com.google.android.play.games", "Google Play Games")
    private val REDDIT = Alternative("com.reddit.frontpage", "Reddit")
    private val X = Alternative("com.twitter.android", "X")
    private val WHATSAPP = Alternative("com.whatsapp", "WhatsApp")
    private val TELEGRAM = Alternative("org.telegram.messenger", "Telegram")
    private val PAYPAL = Alternative("com.paypal.android.p2pmobile", "PayPal")
    private val COMPASS = Alternative("com.google.android.apps.maps", "Google Maps")

    private val MAP: Map<String, List<Alternative>> = mapOf(
        // browsers
        "com.android.browser" to listOf(CHROME, FIREFOX),
        "com.UCMobile" to listOf(CHROME, FIREFOX),
        "com.baidu.searchbox" to listOf(GOOGLE, CHROME),
        // keyboards
        "com.baidu.input_mi" to listOf(GBOARD, SWIFTKEY),
        "com.sohu.inputmethod.sogou.xiaomi" to listOf(GBOARD, SWIFTKEY),
        "com.iflytek.inputmethod.miui" to listOf(GBOARD, SWIFTKEY),
        // video
        "com.miui.video" to listOf(VLC, YOUTUBE),
        "com.tencent.qqlive" to listOf(YOUTUBE),
        "com.qiyi.video" to listOf(YOUTUBE),
        "com.youku.phone" to listOf(YOUTUBE),
        "com.ss.android.ugc.aweme" to listOf(TIKTOK),
        "com.smile.gifmaker" to listOf(TIKTOK, YOUTUBE),
        // music
        "com.miui.player" to listOf(YT_MUSIC, SPOTIFY),
        "com.tencent.qqmusic" to listOf(YT_MUSIC, SPOTIFY),
        "com.netease.cloudmusic" to listOf(YT_MUSIC, SPOTIFY),
        // maps
        "com.autonavi.minimap" to listOf(MAPS),
        "com.baidu.BaiduMap" to listOf(MAPS),
        "com.miui.compass" to listOf(COMPASS),
        // everyday tools
        "com.android.email" to listOf(GMAIL),
        "com.miui.notes" to listOf(KEEP),
        "com.miui.calculator" to listOf(CALCULATOR),
        "com.xiaomi.scanner" to listOf(LENS),
        "com.miui.weather2" to listOf(WEATHER),
        "com.miui.screenrecorder" to listOf(RECORDER),
        "com.miui.cleaner" to listOf(FILES),
        "com.miui.yellowpage" to listOf(PHONE),
        "com.xiaomi.smarthome" to listOf(HOME),
        "com.miui.carlink" to listOf(ANDROID_AUTO),
        "com.xiaomi.gamecenter" to listOf(PLAY_GAMES),
        // assistant, AI
        "com.miui.voiceassist" to listOf(GOOGLE),
        "com.xiaomi.aiasst.vision" to listOf(TRANSCRIBE),
        "com.miui.translation.kingsoft" to listOf(TRANSLATE),
        "com.miui.translation.youdao" to listOf(TRANSLATE),
        "com.miui.translation.xmcloud" to listOf(TRANSLATE),
        "com.miui.translationservice" to listOf(TRANSLATE),
        // payments
        "com.mipay.wallet" to listOf(WALLET),
        "com.miui.nextpay" to listOf(WALLET),
        "com.eg.android.AlipayGphone" to listOf(WALLET, PAYPAL),
        // cloud
        "com.miui.cloudbackup" to listOf(ONE, PHOTOS),
        "com.miui.newmidrive" to listOf(DRIVE, PHOTOS),
        // office, reading, news
        "cn.wps.moffice_eng" to listOf(DOCS, M365),
        "com.duokan.reader" to listOf(BOOKS),
        "com.dragon.read" to listOf(BOOKS),
        "com.ss.android.article.news" to listOf(NEWS),
        "com.miui.newhome" to listOf(NEWS),
        "com.sina.weibo" to listOf(X),
        "com.zhihu.android" to listOf(REDDIT),
        // shopping, messaging
        "com.taobao.taobao" to listOf(AMAZON, ALIEXPRESS),
        "com.jingdong.app.mall" to listOf(AMAZON),
        "com.xunmeng.pinduoduo" to listOf(AMAZON, ALIEXPRESS),
        "com.tencent.mm" to listOf(WHATSAPP, TELEGRAM),
        "com.tencent.mobileqq" to listOf(WHATSAPP, TELEGRAM),
    )

    fun has(pkg: String) = pkg in MAP

    fun all(): Map<String, List<Alternative>> = MAP

    /** Alternatives for [pkg] that aren't installed. */
    fun forPackage(context: Context, pkg: String): List<Alternative> =
        MAP[pkg].orEmpty().filterNot { installed(context, it.pkg) }

    /** One suggestion per app in [apps] that has missing alternatives, de-duplicated. */
    fun suggest(context: Context, apps: List<AppItem>): List<Suggestion> {
        val seen = HashSet<String>()
        return apps.mapNotNull { a ->
            val alts = forPackage(context, a.pkg).filter { seen.add(it.pkg) }
            if (alts.isEmpty()) null else Suggestion(a.pkg, a.label, alts)
        }
    }

    fun installed(context: Context, pkg: String): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getApplicationInfo(pkg, 0).enabled
    }.getOrDefault(false)

    /** Opens the Play Store page of [pkg], or the web page when Play isn't usable. */
    fun open(context: Context, pkg: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
            .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(market) }.recoverCatching { context.startActivity(web) }
    }
}
