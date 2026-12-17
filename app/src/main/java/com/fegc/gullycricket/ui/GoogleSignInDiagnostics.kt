package com.fegc.gullycricket.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest
import java.util.Locale

internal data class SigningFingerprints(val sha1: String, val sha256: String)

internal fun formatSigningDigest(bytes: ByteArray): String =
    bytes.joinToString(":") { "%02X".format(Locale.US, it.toInt() and 0xff) }

/** Public signing certificate fingerprints, never private keys or account tokens. */
@Suppress("DEPRECATION")
internal fun installedSigningCertificates(context: Context): List<SigningFingerprints> = runCatching {
    val manager = context.packageManager
    val certificates = if (Build.VERSION.SDK_INT >= 28) {
        manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            .signingInfo?.apkContentsSigners.orEmpty()
    } else {
        manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures.orEmpty()
    }
    certificates.map { certificate ->
        val bytes = certificate.toByteArray()
        SigningFingerprints(
            formatSigningDigest(MessageDigest.getInstance("SHA-1").digest(bytes)),
            formatSigningDigest(MessageDigest.getInstance("SHA-256").digest(bytes))
        )
    }.also { values ->
        require(values.all { it.sha1.matches(Regex("([0-9A-F]{2}:){19}[0-9A-F]{2}")) &&
            it.sha256.matches(Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}")) })
    }
}.getOrDefault(emptyList())
