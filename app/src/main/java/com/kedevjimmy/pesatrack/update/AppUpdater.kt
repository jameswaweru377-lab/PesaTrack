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

    /**
     * Asks GitHub for the release. The last answer and its ETag are kept, so an unchanged release
     * comes back as 304, which GitHub does not count against the 60-an-hour limit for a network.
     */
    suspend fun newerRelease(context: Context): AppRelease? = withContext(Dispatchers.IO) {
        val cache = context.getSharedPreferences("pesatrack_updates", Context.MODE_PRIVATE)
        val cached = cache.getString("release", null)
        val etag = cache.getString("etag", null)?.takeIf { cached != null }
        val headers = etag?.let { mapOf("If-None-Match" to it) } ?: emptyMap()
        val json = open(URL(AppUpdateRelease.RELEASE_API), headers) { connection ->
            if (connection.responseCode == HttpsURLConnection.HTTP_NOT_MODIFIED) {
                cached ?: throw IOException("No saved release for a 304 answer")
            } else {
                connection.inputStream.bufferedReader().use { it.readText() }.also { body ->
                    // An answer that cannot be read is asked for again, not reused until the next release.
                    connection.getHeaderField("ETag")?.takeIf { AppUpdateRelease.parse(body) != null }?.let { tag ->
                        cache.edit().putString("etag", tag).putString("release", body).apply()
                    }
                }
            }
        }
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

    private fun <T> open(url: URL, headers: Map<String, String> = emptyMap(), read: (HttpsURLConnection) -> T): T {
        check(AppUpdateRelease.isGitHubHost(url.host)) { "PesaTrack only downloads updates from GitHub." }
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "PesaTrack-app-update")
            headers.forEach(connection::setRequestProperty)
            val status = connection.responseCode
            // Redirects to GitHub's download hosts are followed; anywhere else is refused.
            check(AppUpdateRelease.isGitHubHost(connection.url.host)) { "PesaTrack only downloads updates from GitHub." }
            if (status != HttpsURLConnection.HTTP_OK && status != HttpsURLConnection.HTTP_NOT_MODIFIED) {
                android.util.Log.w(TAG, "GitHub answered $status")
                throw GitHubStatusException(
                    status,
                    AppUpdateRelease.isRateLimited(status, connection.getHeaderField("X-RateLimit-Remaining"))
                )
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

/** GitHub answered, but not with the release; [rateLimited] when its hourly limit for this network is used up. */
internal class GitHubStatusException(val status: Int, val rateLimited: Boolean) : IOException("GitHub answered $status")
