package com.suntok.patcher.patch

import android.content.Context
import com.android.apksig.ApkSigner
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

object ApkSignerTool {

    private const val KEYSTORE_ASSET = "suntok-debug.p12"
    private const val KEYSTORE_PASS = "suntok123"
    private const val KEY_ALIAS = "suntok"

    fun sign(context: Context, inputApk: File, outputApk: File) {
        if (outputApk.exists()) outputApk.delete()
        outputApk.parentFile?.mkdirs()

        val (privateKey, cert) = loadKey(context)
        val signerConfig = ApkSigner.SignerConfig.Builder(
            "suntok",
            privateKey,
            listOf(cert)
        ).build()

        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(inputApk)
            .setOutputApk(outputApk)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()
    }

    private fun loadKey(context: Context): Pair<PrivateKey, X509Certificate> {
        val ks = KeyStore.getInstance("PKCS12")
        context.assets.open(KEYSTORE_ASSET).use { input ->
            ks.load(input, KEYSTORE_PASS.toCharArray())
        }
        val key = ks.getKey(KEY_ALIAS, KEYSTORE_PASS.toCharArray()) as PrivateKey
        val cert = ks.getCertificate(KEY_ALIAS) as X509Certificate
        return key to cert
    }
}
