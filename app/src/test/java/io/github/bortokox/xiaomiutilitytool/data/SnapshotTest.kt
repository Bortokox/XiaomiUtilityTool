package io.github.bortokox.xiaomiutilitytool.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotTest {

    private fun backup(settings: Map<String, String>) = Backup(
        created = "2026-12-12T12:00:00", device = "Xiaomi test", rom = "OS2.0.1.0.VNCCNXM",
        removed = setOf("com.miui.analytics"), disabled = emptySet(), power = emptyMap(), settings = settings,
    )

    @Test
    fun settingsSurviveJsonRoundTrip() {
        val b = backup(mapOf("private_dns_specifier" to "dns.adguard-dns.com", "private_dns_mode" to "hostname"))
        val back = Backup.parse(b.toJson())
        assertEquals(b.settings, back.settings)
        assertEquals(b.removed, back.removed)
    }

    @Test
    fun unsafeOrUnknownSettingsAreDropped() {
        val json = backup(emptyMap()).toJson().replace(
            "\"settings\": {}",
            "\"settings\": {\"ntp_server\": \"x'; reboot; '\", \"adb_enabled\": \"1\", \"private_dns_mode\": \"off\"}",
        )
        assertEquals(mapOf("private_dns_mode" to "off"), Backup.parse(json).settings)
    }

    @Test
    fun oldBackupsWithoutSettingsStillParse() {
        val json = backup(emptyMap()).toJson().replace(Regex(",\\s*\"settings\": \\{}"), "")
        assertTrue(Backup.parse(json).settings.isEmpty())
    }

    @Test
    fun planListsChangedSettingsHostnameBeforeMode() {
        val b = backup(mapOf("private_dns_mode" to "hostname", "private_dns_specifier" to "dns.adguard-dns.com",
            "ntp_server" to "time.google.com"))
        val plan = RestorePlan.build(b, emptyList(), emptyMap(), emptyMap(),
            mapOf("private_dns_mode" to "opportunistic", "ntp_server" to "time.google.com"))
        assertEquals(listOf("private_dns_specifier" to "dns.adguard-dns.com", "private_dns_mode" to "hostname"), plan.settings)
        assertFalse(plan.isEmpty)
        // without current settings (old callers) nothing is planned for settings
        assertTrue(RestorePlan.build(b, emptyList(), emptyMap()).settings.isEmpty())
    }

    @Test
    fun dnsHostnameValidation() {
        listOf("dns.adguard-dns.com", "abc123.dns.nextdns.io", "one.one.one.one").forEach {
            assertTrue(it, DnsRepository.HOST_RE.matches(it))
        }
        listOf("", "localhost", "dns.google'; reboot", "-bad.example.com", "1.1.1.1", "a..b.com").forEach {
            assertFalse(it, DnsRepository.HOST_RE.matches(it))
        }
    }
}
