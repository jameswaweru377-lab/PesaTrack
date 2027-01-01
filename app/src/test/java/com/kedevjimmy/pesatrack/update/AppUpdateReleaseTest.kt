package com.kedevjimmy.pesatrack.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateReleaseTest {
    private val body = "Release-signed PesaTrack from source commit e05188e5f14ca204cc676b8cf29d3a91dcecb1df " +
        "(version 0.1.2897, Android versionCode 202897). Full and Update APKs contain the same verified binary."

    private fun release(
        body: String = this.body,
        name: String = "PesaTrack-Update.apk",
        url: String = "https://github.com/jameswaweru377-lab/PesaTrack/releases/download/ci-apk/PesaTrack-Update.apk"
    ) = """{"tag_name":"ci-apk","body":${quote(body)},"assets":[
        {"name":"PesaTrack-Full.apk","size":53554827,
         "browser_download_url":"https://github.com/jameswaweru377-lab/PesaTrack/releases/download/ci-apk/PesaTrack-Full.apk"},
        {"name":"$name","size":53554827,"browser_download_url":"$url"}]}"""

    private fun quote(text: String) = "\"" + text.replace("\"", "\\\"") + "\""

    @Test
    fun readsVersionAndUpdateApkFromThePublishedReleaseWording() {
        val parsed = AppUpdateRelease.parse(release())!!
        assertEquals(202897L, parsed.versionCode)
        assertEquals("0.1.2897", parsed.versionName)
        assertEquals(53554827L, parsed.sizeBytes)
        assertTrue(parsed.apkUrl.endsWith("/ci-apk/PesaTrack-Update.apk"))
    }

    @Test
    fun offersOnlyAHigherVersionCode() {
        val parsed = AppUpdateRelease.parse(release())
        assertEquals(parsed, AppUpdateRelease.newerThan(parsed, 202896L))
        assertNull(AppUpdateRelease.newerThan(parsed, 202897L))
        assertNull(AppUpdateRelease.newerThan(parsed, 202900L))
        assertNull(AppUpdateRelease.newerThan(null, 1L))
    }

    @Test
    fun rejectsReleasesItCannotTrust() {
        assertNull(AppUpdateRelease.parse(release(body = "Release-signed PesaTrack with no version")))
        assertNull(AppUpdateRelease.parse(release(name = "PesaTrack-Other.apk")))
        assertNull(AppUpdateRelease.parse(release(url = "https://example.com/PesaTrack-Update.apk")))
        assertNull(AppUpdateRelease.parse(release(url = "https://github.com/someone/PesaTrack/releases/download/ci-apk/PesaTrack-Update.apk")))
        assertNull(AppUpdateRelease.parse("not json"))
        assertNull(AppUpdateRelease.parse("""{"message":"Not Found"}"""))
    }

    @Test
    fun recognisesGitHubsUsedUpLimit() {
        assertTrue(AppUpdateRelease.isRateLimited(429, null))
        assertTrue(AppUpdateRelease.isRateLimited(403, "0"))
        assertFalse(AppUpdateRelease.isRateLimited(403, "12"))
        assertFalse(AppUpdateRelease.isRateLimited(403, null))
        assertFalse(AppUpdateRelease.isRateLimited(404, "0"))
        assertFalse(AppUpdateRelease.isRateLimited(500, null))
    }

    @Test
    fun keepsRequestsOnGitHub() {
        assertTrue(AppUpdateRelease.isGitHubHost("api.github.com"))
        assertTrue(AppUpdateRelease.isGitHubHost("github.com"))
        assertTrue(AppUpdateRelease.isGitHubHost("release-assets.githubusercontent.com"))
        assertTrue(AppUpdateRelease.isGitHubHost("objects.githubusercontent.com"))
        assertFalse(AppUpdateRelease.isGitHubHost("pesatrack.example.workers.dev"))
        assertFalse(AppUpdateRelease.isGitHubHost("github.com.example.com"))
        assertFalse(AppUpdateRelease.isGitHubHost("evilgithubusercontent.com"))
        assertFalse(AppUpdateRelease.isGitHubHost(null))
    }
}
