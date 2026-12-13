// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import dev.viagaralauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

object RootInstaller {

    private val SU_PATHS = arrayOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/data/local/su",
        "/apex/com.android.runtime/bin/su",
    )

    /**
     * Checks whether a 'su' binary exists on the system (Magisk, KernelSU, APatch, SuperSU, etc.).
     */
    fun isRootAvailable(): Boolean {
        try {
            for (p in SU_PATHS) {
                if (File(p).exists()) return true
            }
            val pathEnv = System.getenv("PATH") ?: ""
            for (dir in pathEnv.split(":")) {
                if (dir.isNotBlank() && File(dir.trim(), "su").exists()) {
                    return true
                }
            }
        } catch (_: Throwable) {}
        return false
    }

    /**
     * Attempts silent verified self-update via root ('pm install -S <size> -r < <cacheApk>').
     * Rejects APKs with mismatched package name, downgrade versionCode, or untrusted signing certificates.
     */
    suspend fun installApkViaRoot(
        context: Context,
        apkUri: Uri,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!BuildConfig.ENABLE_SELF_UPDATER) {
            return@withContext Result.failure(UnsupportedOperationException("Self-update is disabled in this build."))
        }
        val cacheFile = File(context.cacheDir, "viagara_update_temp.apk")
        try {
            // 1. Copy the APK from content/file URI to private internal cache
            context.contentResolver.openInputStream(apkUri)?.use { input ->
                cacheFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Não foi possível ler o arquivo da atualização."))

            if (!cacheFile.exists() || cacheFile.length() <= 0) {
                return@withContext Result.failure(IllegalStateException("Arquivo temporário da atualização vazio ou inválido."))
            }

            // 2. Verify package identity, version code, and signing certificate against current install
            verifyUpdateArchiveMatchesInstalledApp(context, cacheFile)?.let { mismatchError ->
                return@withContext Result.failure(SecurityException(mismatchError))
            }

            // 3. Pipe the private verified APK directly into pm install without staging world-readable copies
            val apkSize = cacheFile.length()
            val cachePath = cacheFile.absolutePath
            val shellScript = """pm install -S $apkSize -r < "$cachePath""""

            val process = ProcessBuilder("su", "-c", shellScript)
                .redirectErrorStream(true)
                .start()

            val output = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()

            if (exitCode == 0 && output.contains("Success", ignoreCase = true)) {
                try {
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    if (launchIntent != null) {
                        context.startActivity(launchIntent)
                    }
                } catch (_: Throwable) {}

                Result.success(Unit)
            } else {
                val errorMsg = output.lines().filter { it.isNotBlank() }.joinToString("\n").ifBlank {
                    "Erro ao executar pm install via su (exit code $exitCode)"
                }
                Result.failure(RuntimeException(errorMsg))
            }
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            try {
                if (cacheFile.exists()) {
                    cacheFile.delete()
                }
            } catch (_: Throwable) {}
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyUpdateArchiveMatchesInstalledApp(context: Context, apkFile: File): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return "APK inválido ou corrompido."
        if (archiveInfo.packageName != context.packageName) {
            return "APK rejeitado: pacote incompatível (${archiveInfo.packageName})."
        }

        val installedInfo = pm.getPackageInfo(context.packageName, flags)
        val installedVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installedInfo.longVersionCode
        } else {
            installedInfo.versionCode.toLong()
        }
        val archiveVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            archiveInfo.versionCode.toLong()
        }
        if (archiveVersion < installedVersion) {
            return "APK rejeitado: downgrade de versão não permitido ($archiveVersion < $installedVersion)."
        }

        val installedCerts = extractSignerDigests(installedInfo)
        val archiveCerts = extractSignerDigests(archiveInfo)
        if (installedCerts.isEmpty() || archiveCerts.isEmpty() || installedCerts.intersect(archiveCerts).isEmpty()) {
            return "APK rejeitado: assinatura digital não corresponde ao aplicativo instalado."
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun extractSignerDigests(pkgInfo: PackageInfo): Set<String> {
        val rawSignatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
        } else {
            pkgInfo.signatures
        } ?: return emptySet()

        val digest = MessageDigest.getInstance("SHA-256")
        return rawSignatures.mapNotNull { sig ->
            runCatching {
                digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }
}
