package io.github.bortokox.xiaomiutilitytool.translate

import com.android.apksig.ApkSigner
import java.io.File
import java.security.PrivateKey
import java.security.cert.X509Certificate

/** Signs APKs with apksig (v1 + v2 + v3), aligning stored entries and native libraries. */
object ApkSigning {
    fun sign(input: File, output: File, key: PrivateKey, cert: X509Certificate) {
        val signer = ApkSigner.SignerConfig.Builder("XUT", key, listOf(cert)).build()
        ApkSigner.Builder(listOf(signer))
            .setInputApk(input)
            .setOutputApk(output)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setLibraryPageAlignmentBytes(16384)
            .build()
            .sign()
    }
}
