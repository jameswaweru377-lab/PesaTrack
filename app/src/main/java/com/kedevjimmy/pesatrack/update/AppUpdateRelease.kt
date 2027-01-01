package com.kedevjimmy.pesatrack.update

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** The signed APK that the rolling `ci-apk` GitHub release offers. */
internal data class AppRelease(
    val versionCode: Long,
    val versionName: String?,
    val apkUrl: String,
    val sizeBytes: Long
)

/**
 * Reads the `ci-apk` release that tools/publish_rolling_apks.sh writes. The release body states
 * "(version X, Android versionCode N)"; that wording is the contract between the script and the app.
 */
internal object AppUpdateRelease {
    const val RELEASE_API = "https://api.github.com/repos/jameswaweru377-lab/PesaTrack/releases/tags/ci-apk"
    const val APK_NAME = "PesaTrack-Update.apk"
    private const val APK_URL = "https://github.com/jameswaweru377-lab/PesaTrack/releases/download/ci-apk/$APK_NAME"
    private val versionCodeText = Regex("""Android versionCode (\d+)""")
    private val versionNameText = Regex("""\(version ([0-9][0-9.]*),""")

    /** The release's update APK, or null when the JSON is not a release this app can trust. */
    fun parse(json: String): AppRelease? {
        val root = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return null
        val body = root.text("body") ?: return null
        val code = versionCodeText.find(body)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        val asset = root.getAsJsonArray("assets")
            ?.mapNotNull { it as? JsonObject }
            ?.firstOrNull { it.text("name") == APK_NAME }
            ?: return null
        val url = asset.text("browser_download_url")?.takeIf { it.equals(APK_URL, ignoreCase = true) } ?: return null
        val size = asset.get("size")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
        return AppRelease(code, versionNameText.find(body)?.groupValues?.get(1), url, size)
    }

    fun newerThan(release: AppRelease?, installedVersionCode: Long): AppRelease? =
        release?.takeIf { it.versionCode > installedVersionCode }

    /** GitHub signals a used-up limit with 429, or with 403 and no requests remaining. */
    fun isRateLimited(status: Int, remaining: String?): Boolean =
        status == 429 || status == 403 && remaining?.trim() == "0"

    /** Requests and their redirects must stay on GitHub's own hosts. */
    fun isGitHubHost(host: String?): Boolean {
        val name = host?.lowercase() ?: return false
        return name == "github.com" || name == "api.github.com" ||
            name.endsWith(".githubusercontent.com")
    }

    private fun JsonObject.text(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
}
