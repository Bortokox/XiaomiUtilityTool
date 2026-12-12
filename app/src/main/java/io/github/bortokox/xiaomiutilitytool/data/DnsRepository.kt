package io.github.bortokox.xiaomiutilitytool.data

import android.os.SystemClock
import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.util.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

enum class DnsKind(@StringRes val labelRes: Int) {
    ADS(R.string.dns_kind_ads), FAMILY(R.string.dns_kind_family), SECURITY(R.string.dns_kind_security),
    PLAIN(R.string.dns_kind_plain),
}

/** A DNS-over-TLS provider usable as Android's Private DNS hostname. */
data class DnsPreset(val host: String, val name: String, val kind: DnsKind, @StringRes val descRes: Int)

data class DnsState(val mode: String, val host: String) {
    val activeHost get() = if (mode == "hostname") host else null
}

/** Private DNS (DNS over TLS, port 853) with presets and a reachability test. */
class DnsRepository {

    suspend fun current(): DnsState {
        val out = ShizukuShell.exec(
            "echo \"m=$(settings get global private_dns_mode)\"; echo \"h=$(settings get global private_dns_specifier)\""
        ).output.lineSequence().associate { it.substringBefore('=') to it.substringAfter('=', "").trim() }
        fun v(k: String) = out[k]?.takeIf { it.isNotEmpty() && it != "null" }
        // Unset mode means the Android default, "opportunistic" (Automatic).
        return DnsState(v("m") ?: "opportunistic", v("h").orEmpty())
    }

    /**
     * Opens a TLS connection to [host]:853 like Android's resolver would and checks the
     * certificate. Returns the handshake time in ms. A host that fails here would leave the
     * phone without DNS (no internet), so the UI only applies hosts that pass.
     */
    suspend fun test(host: String): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(HOST_RE.matches(host)) { str(R.string.dns_invalid_host) }
            val t0 = SystemClock.elapsedRealtime()
            Socket().use { raw ->
                raw.connect(InetSocketAddress(host, 853), TIMEOUT)
                raw.soTimeout = TIMEOUT
                val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(raw, host, 853, false) as SSLSocket
                tls.use {
                    it.startHandshake()
                    check(HttpsURLConnection.getDefaultHostnameVerifier().verify(host, it.session)) {
                        str(R.string.dns_bad_cert)
                    }
                }
            }
            SystemClock.elapsedRealtime() - t0
        }
    }

    /** host == null: off; "" : automatic; otherwise that hostname. */
    suspend fun set(host: String?): ActionResult {
        val before = runCatching { current() }.getOrNull()
        return ActivityLog.record(
            setRaw(host),
            before?.let { Undo.of(Undo.DNS, "mode" to it.mode, "host" to it.host) },
        )
    }

    private suspend fun setRaw(host: String?): ActionResult {
        val label = str(R.string.dns_action, when (host) {
            null -> str(R.string.off)
            "" -> str(R.string.dns_automatic)
            else -> host
        })
        val cmd = when {
            host == null -> "settings put global private_dns_mode off"
            host.isEmpty() -> "settings put global private_dns_mode opportunistic"
            HOST_RE.matches(host) ->
                "settings put global private_dns_specifier '$host' && settings put global private_dns_mode hostname"
            else -> return ActionResult("dns", label, false, str(R.string.dns_invalid_host))
        }
        val r = ShizukuShell.exec(cmd)
        val now = current()
        val ok = r.ok && when (host) {
            null -> now.mode == "off"
            "" -> now.mode == "opportunistic"
            else -> now.mode == "hostname" && now.host == host
        }
        return ActionResult("dns", label, ok, if (ok) str(R.string.dns_done) else r.output.ifBlank { "exit ${r.exitCode}" })
    }

    companion object {
        private const val TIMEOUT = 5000
        val HOST_RE = Regex("^(?=.{1,253}$)([A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,63}$")

        val PRESETS = listOf(
            DnsPreset("dns.adguard-dns.com", "AdGuard", DnsKind.ADS, R.string.dns_d_adguard),
            DnsPreset("adblock.dns.mullvad.net", "Mullvad Adblock", DnsKind.ADS, R.string.dns_d_mullvad_ads),
            DnsPreset("family.adguard-dns.com", "AdGuard Family", DnsKind.FAMILY, R.string.dns_d_adguard_family),
            DnsPreset("family.cloudflare-dns.com", "Cloudflare Family", DnsKind.FAMILY, R.string.dns_d_cf_family),
            DnsPreset("dns.quad9.net", "Quad9", DnsKind.SECURITY, R.string.dns_d_quad9),
            DnsPreset("security.cloudflare-dns.com", "Cloudflare Security", DnsKind.SECURITY, R.string.dns_d_cf_security),
            DnsPreset("one.one.one.one", "Cloudflare", DnsKind.PLAIN, R.string.dns_d_cloudflare),
            DnsPreset("dns.google", "Google", DnsKind.PLAIN, R.string.dns_d_google),
            DnsPreset("dns.mullvad.net", "Mullvad", DnsKind.PLAIN, R.string.dns_d_mullvad),
        )

        const val AD_BLOCKING_DEFAULT = "dns.adguard-dns.com"
    }
}
