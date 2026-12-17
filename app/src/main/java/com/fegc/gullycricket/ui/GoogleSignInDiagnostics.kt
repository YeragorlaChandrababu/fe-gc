package com.fegc.gullycricket.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest
import java.util.Locale

/** Public signing certificate fingerprints, never private keys or account tokens. */
@Suppress("DEPRECATION")
internal fun installedSigningFingerprints(context: Context): String = runCatching {
    val manager = context.packageManager
    val certificates = if (Build.VERSION.SDK_INT >= 28) {
        manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            .signingInfo?.apkContentsSigners.orEmpty()
    } else {
        manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures.orEmpty()
    }
    buildString {
        appendLine("Package: ${context.packageName}")
        certificates.forEach { certificate ->
            listOf("SHA-1", "SHA-256").forEach { algorithm ->
                val fingerprint = MessageDigest.getInstance(algorithm).digest(certificate.toByteArray())
                    .joinToString(":") { "%02X".format(Locale.US, it.toInt() and 0xff) }
                appendLine("$algorithm: $fingerprint")
            }
        }
    }.trim()
}.getOrElse { "Signing fingerprints could not be read. Use the APK's apksigner verify --print-certs report." }
