package com.zlc.apkmanager.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** 列表里每个应用的基本信息 */
data class AppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val isSystem: Boolean,
    val sizeBytes: Long,
    val firstInstall: Long,
    val lastUpdate: Long,
    val sourceDir: String,
    val splitSourceDirs: List<String>,
    val targetSdk: Int,
    val minSdk: Int,
) {
    val isSplit: Boolean get() = splitSourceDirs.isNotEmpty()
    val allApkPaths: List<String> get() = listOf(sourceDir) + splitSourceDirs
}

/** 详情页才读取的信息（比较慢，所以单独加载） */
data class AppDetails(
    val permissions: List<String>,
    val signatureSha256: String?,
    val signer: String?,
)

@Suppress("DEPRECATION")
fun PackageManager.packageInfoCompat(pkg: String, flags: Int): PackageInfo =
    if (Build.VERSION.SDK_INT >= 33) {
        getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
        getPackageInfo(pkg, flags)
    }

@Suppress("DEPRECATION")
fun PackageManager.installedPackagesCompat(flags: Int): List<PackageInfo> =
    if (Build.VERSION.SDK_INT >= 33) {
        getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
        getInstalledPackages(flags)
    }

class AppRepository(context: Context) {

    private val pm: PackageManager = context.applicationContext.packageManager

    suspend fun loadApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        pm.installedPackagesCompat(0).mapNotNull { toAppInfo(it) }
    }

    private fun toAppInfo(pi: PackageInfo): AppInfo? {
        val ai: ApplicationInfo = pi.applicationInfo ?: return null
        val source: String = ai.sourceDir ?: return null
        val splits = ai.splitSourceDirs?.toList().orEmpty()
        val size = (listOf(source) + splits).sumOf { File(it).length() }
        return AppInfo(
            packageName = pi.packageName,
            label = ai.loadLabel(pm).toString().ifBlank { pi.packageName },
            versionName = pi.versionName ?: "未知",
            versionCode = pi.longVersionCode,
            isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            sizeBytes = size,
            firstInstall = pi.firstInstallTime,
            lastUpdate = pi.lastUpdateTime,
            sourceDir = source,
            splitSourceDirs = splits,
            targetSdk = ai.targetSdkVersion,
            minSdk = ai.minSdkVersion,
        )
    }

    suspend fun loadDetails(pkg: String): AppDetails = withContext(Dispatchers.IO) {
        try {
            val pi = pm.packageInfoCompat(
                pkg,
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES
            )
            val signingInfo = pi.signingInfo
            val cert: ByteArray? = when {
                signingInfo == null -> null
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners?.firstOrNull()?.toByteArray()
                else -> signingInfo.signingCertificateHistory?.lastOrNull()?.toByteArray()
            }
            AppDetails(
                permissions = pi.requestedPermissions?.sorted().orEmpty(),
                signatureSha256 = cert?.let { sha256(it) },
                signer = cert?.let { subjectOf(it) },
            )
        } catch (e: PackageManager.NameNotFoundException) {
            AppDetails(emptyList(), null, null)
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString(":") { "%02X".format(it) }

    private fun subjectOf(bytes: ByteArray): String? = runCatching {
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(bytes)) as X509Certificate
        cert.subjectX500Principal.name
    }.getOrNull()
}
