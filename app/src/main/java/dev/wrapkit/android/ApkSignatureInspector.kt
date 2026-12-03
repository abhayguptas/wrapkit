package dev.wrapkit.android

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest
import java.util.Locale

internal data class BuildVerificationInfo(
    val signingSha256: String,
    val matchesOfficialReleaseKey: Boolean,
)

internal object ApkSignatureInspector {
    const val OFFICIAL_RELEASE_SHA256 =
        "9F:B0:B2:8F:77:63:AF:EF:79:FC:E8:A9:5E:26:5A:2F:35:8C:E3:BF:E7:F9:BE:C6:37:59:0D:2A:64:41:F6:90"

    @Suppress("DEPRECATION")
    fun inspect(context: Context): BuildVerificationInfo {
        val digest = try {
            val pkg = context.packageName
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = context.packageManager.getPackageInfo(
                    pkg,
                    PackageManager.GET_SIGNING_CERTIFICATES,
                )
                val signingInfo = info.signingInfo
                when {
                    signingInfo == null -> emptyArray()
                    signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                    else -> signingInfo.signingCertificateHistory
                }
            } else {
                context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
                    ?: emptyArray()
            }
            val certBytes = signatures.firstOrNull()?.toByteArray()
            if (certBytes == null) {
                "Unavailable"
            } else {
                MessageDigest.getInstance("SHA-256")
                    .digest(certBytes)
                    .joinToString(":") { b -> String.format(Locale.US, "%02X", b) }
            }
        } catch (_: Exception) {
            "Unavailable"
        }
        return BuildVerificationInfo(
            signingSha256 = digest,
            matchesOfficialReleaseKey = digest.equals(OFFICIAL_RELEASE_SHA256, ignoreCase = true),
        )
    }
}
