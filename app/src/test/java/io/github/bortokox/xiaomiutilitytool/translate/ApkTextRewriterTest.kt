package io.github.bortokox.xiaomiutilitytool.translate

import com.android.apksig.ApkVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.ZipFile

class ApkTextRewriterTest {

    private fun fixture(): File {
        val f = File.createTempFile("zhfixture", ".apk")
        javaClass.classLoader!!.getResourceAsStream("zh-fixture.apk")!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        return f
    }

    /** Pretend translator: wraps the Chinese piece so we can see exactly what was sent. */
    private fun fake(s: String) = "EN(${s.length})"

    @Test fun segmentsKeepFormatSpecifiers() {
        assertEquals("EN(3) %1\$sEN(4)%2\$dEN(5)", Cjk.translate("你好, %1\$s! 你有%2\$d条新消息.", ::fake))
        assertEquals("Version 1.0\nEN(4)", Cjk.translate("Version 1.0\n更新日志", ::fake))
        assertEquals("<b>EN(2)</b>", Cjk.translate("<b>粗体</b>", ::fake))
        assertNull(Cjk.translate("Hello", ::fake))
    }

    @Test fun rewritesAndSigns() {
        val input = fixture()
        val before = ApkTextRewriter.analyze(input)
        assertTrue(before.chinese.containsAll(listOf("小米工具", "设置中心", "确定", "好的 😀")))
        assertTrue("styled strings are left alone", "这是粗体文字" !in before.chinese)

        val map = before.chinese.associateWith { Cjk.translate(it, ::fake)!! }
        assertEquals("EN(3)%1\$sEN(3)%2\$dEN(5)", map["你好，%1\$s！你有%2\$d条新消息。"])

        val unsigned = File.createTempFile("unsigned", ".apk")
        val replaced = ApkTextRewriter.rewrite(input, unsigned, map)
        assertEquals(before.chinese.size, replaced)

        val after = ApkTextRewriter.analyze(unsigned)
        assertTrue("left: ${after.chinese}", after.chinese.isEmpty())
        ZipFile(unsigned).use { z -> assertEquals(java.util.zip.ZipEntry.STORED, z.getEntry("resources.arsc").method) }

        val (key, cert) = testKey()
        val signed = File.createTempFile("signed", ".apk")
        ApkSigning.sign(unsigned, signed, key, cert)
        val result = ApkVerifier.Builder(signed).build().verify()
        assertTrue(result.errors.toString(), result.isVerified)
        assertTrue(result.isVerifiedUsingV2Scheme)

        System.getenv("XUT_TEST_OUT")?.let { signed.copyTo(File(it), overwrite = true) }
        assertFalse(ApkTextRewriter.analyze(signed).chinese.any())
    }

    private fun testKey(): Pair<PrivateKey, X509Certificate> {
        val ks = File.createTempFile("keystore", ".p12").apply { delete() }
        val p = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/keytool").path, "-genkeypair", "-keystore", ks.path,
            "-storetype", "PKCS12", "-storepass", "secret", "-alias", "k", "-keyalg", "RSA", "-keysize", "2048",
            "-validity", "1", "-dname", "CN=Test",
        ).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        assertEquals(out, 0, p.waitFor())
        val store = KeyStore.getInstance("PKCS12").apply { ks.inputStream().use { load(it, "secret".toCharArray()) } }
        return store.getKey("k", "secret".toCharArray()) as PrivateKey to store.getCertificate("k") as X509Certificate
    }
}

/** Optional: XUT_STRESS_APK=/path/app.apk XUT_STRESS_OUT=/path/out.apk runs the rewriter on a real APK. */
class ApkStressTest {
    @Test fun realApk() {
        val path = System.getenv("XUT_STRESS_APK") ?: return
        val a = ApkTextRewriter.analyze(File(path))
        println("chinese=${a.chinese.size} total=${a.total} files=${a.files}")
        val map = a.chinese.associateWith { s -> Cjk.translate(s) { "T" + it.length } ?: s }
        val out = File(System.getenv("XUT_STRESS_OUT"))
        val n = ApkTextRewriter.rewrite(File(path), out, map)
        println("replaced=$n left=${ApkTextRewriter.analyze(out).chinese.size}")
    }
}
