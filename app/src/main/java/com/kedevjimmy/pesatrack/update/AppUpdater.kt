package com.kedevjimmy.pesatrack.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.kedevjimmy.pesatrack.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * Downloads PesaTrack's own signed APK from GitHub and hands it to Android's installer.
 * Only GitHub is contacted, and nothing about the person or their money is sent.
 */
internal object AppUpdater {
    private const val TAG = "PesaTrackUpdate"
    private const val APK_TYPE = "application/vnd.android.package-archive"

    /** One quiet check per app launch. */
    @Volatile
    var launchChecked = false

    suspend fun newerRelease(): AppRelease? = withContext(Dispatchers.IO) {
        val json = open(URL(AppUpdateRelease.RELEASE_API)) { it.inputStream.bufferedReader().use { r -> r.readText() } }
        val release = AppUpdateRelease.parse(json)
        if (release == null) android.util.Log.w(TAG, "Update release could not be read")
        AppUpdateRelease.newerThan(release, BuildConfig.VERSION_CODE.toLong())
    }

    /** Downloads the APK into the app's cache and checks it is a newer PesaTrack with the same signer. */
    suspend fun download(context: Context, release: AppRelease, progress: (Float?) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val part = File(dir, "${AppUpdateRelease.APK_NAME}.part")
            val apk = File(dir, AppUpdateRelease.APK_NAME)
            apk.delete()
            open(URL(release.apkUrl)) { connection ->
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
                var copied = 0L
                var shown = -1
                connection.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            val percent = if (total > 0) (copied * 100 / total).toInt() else -1
                            if (percent != shown) {
                                shown = percent
                                progress(if (percent >= 0) percent / 100f else null)
                            }
                        }
                    }
                }
            }
            try {
                verify(context, part)
            } catch (error: IllegalStateException) {
                part.delete()
                throw error
            }
            if (!part.renameTo(apk)) throw IOException("Update file could not be saved")
            apk
        }

    /** Removes an APK left from an earlier update, which has either installed or been abandoned. */
    fun clearDownloads(context: Context) {
        File(context.cacheDir, "updates").deleteRecursively()
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    @RequiresApi(Build.VERSION_CODES.O)
    fun allowInstallsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.shared", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun <T> open(url: URL, read: (HttpsURLConnection) -> T): T {
        check(AppUpdateRelease.isGitHubHost(url.host)) { "PesaTrack only downloads updates from GitHub." }
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "PesaTrack-app-update")
            val status = connection.responseCode
            // Redirects to GitHub's download hosts are followed; anywhere else is refused.
            check(AppUpdateRelease.isGitHubHost(connection.url.host)) { "PesaTrack only downloads updates from GitHub." }
            if (status != HttpsURLConnection.HTTP_OK) {
                android.util.Log.w(TAG, "GitHub answered $status")
                throw IOException("GitHub answered $status")
            }
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun verify(context: Context, apk: File) {
        val manager = context.packageManager
        val archive = manager.getPackageArchiveInfo(apk.path, signerFlag())
        check(archive != null && archive.packageName == context.packageName) {
            "The download was not a PesaTrack update. Try again later."
        }
        check(PackageInfoCompat.getLongVersionCode(archive) > BuildConfig.VERSION_CODE.toLong()) {
            "This download is not newer than the PesaTrack on your phone."
        }
        val update = signers(archive)
        val installed = signers(manager.getPackageInfo(context.packageName, signerFlag()))
        if (update == null || installed == null) {
            android.util.Log.w(TAG, "Signer could not be compared; Android's installer will check it")
            return
        }
        check(update.any { it in installed }) {
            "This update is signed differently from the PesaTrack on your phone, so Android would not keep your data. Nothing was installed."
        }
    }

    @Suppress("DEPRECATION")
    private fun signerFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String>? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else {
            info.signatures
        }
        return signatures?.takeIf { it.isNotEmpty() }?.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        }?.toSet()
    }
}
