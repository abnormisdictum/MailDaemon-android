package io.github.abnormisdictum.maildaemon.door

import android.content.pm.PackageManager
import android.os.Build

/** Recognises the one app that may use the door: by its package name and by the key it is signed with. */
class CallerCheck(
    private val packages: PackageManager,
    private val name: String = LAUNCHER,
    private val certificate: String = LAUNCHER_CERTIFICATE,
) {
    /** [caller] and [uid] must come from Android, never from the request. */
    fun accepts(caller: String?, uid: Int): Boolean =
        Build.VERSION.SDK_INT >= 28 && caller == name &&
            packages.hasSigningCertificate(uid, bytes(certificate), PackageManager.CERT_INPUT_SHA256)

    /** Whether the [door] of another app, by its authority, is the launcher's. */
    @Suppress("DEPRECATION") // The new way is for Android 13 and later, and does the same.
    fun owns(door: String): Boolean =
        Build.VERSION.SDK_INT >= 28 && packages.resolveContentProvider(door, 0)?.packageName == name &&
            packages.hasSigningCertificate(name, bytes(certificate), PackageManager.CERT_INPUT_SHA256)

    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private companion object {
        const val LAUNCHER = "app.locallauncher"

        /** SHA-256 of the certificate Alfodr Launcher's releases are signed with. */
        const val LAUNCHER_CERTIFICATE = "91296253c8e1e4d199cb0b6599f374c5808684ca105f7a962e457dcb05bc2057"
    }
}
