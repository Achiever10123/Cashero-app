package org.cashero.ai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class AppUpdateManagerTest {

    @Test
    fun parsesNewerReleaseAndPrefersLatestApkAssetWithChecksum() {
        val sampleJson = """
            {
              "tag_name": "v3.2.0",
              "name": "Cashero AI 3.2.0",
              "body": "Faster PIN unlock — smoother animations",
              "html_url": "https://github.com/Achiever10123/Cashero-app/releases/tag/v3.2.0",
              "draft": false,
              "assets": [
                {
                  "name": "cashero-ai-3.2.0.apk",
                  "browser_download_url": "https://github.com/Achiever10123/Cashero-app/releases/download/v3.2.0/cashero-ai-3.2.0.apk",
                  "size": 12000000
                },
                {
                  "name": "cashero-ai-latest.apk",
                  "browser_download_url": "https://github.com/Achiever10123/Cashero-app/releases/download/v3.2.0/cashero-ai-latest.apk",
                  "size": 12582912
                },
                {
                  "name": "cashero-ai-latest.apk.sha256",
                  "browser_download_url": "https://github.com/Achiever10123/Cashero-app/releases/download/v3.2.0/cashero-ai-latest.apk.sha256",
                  "size": 90
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateManager.parseReleaseJson(sampleJson, "3.1.0", 25)
        assertNotNull(info)
        assertTrue(info!!.isUpdateAvailable)
        assertEquals("v3.2.0", info.latestTag)
        assertEquals("cashero-ai-latest.apk", info.apkName)
        assertEquals("12.0 MB", AppUpdateManager.formatBytes(info.apkSizeBytes))
        assertTrue(info.sha256Url!!.endsWith("cashero-ai-latest.apk.sha256"))
        assertFalse(info.releaseNotes.contains("\u2014"))
    }

    @Test
    fun detectsSameVersionAsUpToDateAndNewerBuildNumberAsUpdate() {
        assertFalse(AppUpdateManager.isRemoteNewer("v3.1.0", "", "3.1.0", 25))
        assertFalse(AppUpdateManager.isRemoteNewer("v3.0.9", "", "3.1.0", 25))
        assertTrue(AppUpdateManager.isRemoteNewer("v3.1.1", "", "3.1.0", 25))
        assertTrue(AppUpdateManager.isRemoteNewer("v3.1.0+26", "", "3.1.0", 25))
        assertTrue(AppUpdateManager.isRemoteNewer("latest", "Cashero AI 3.1.0 build 27", "3.1.0", 25))
    }

    @Test
    fun enforcesHttpsGitHubHostAllowlist() {
        assertTrue(AppUpdateManager.isAllowedDownloadUrl("https://github.com/Achiever10123/Cashero-app/releases/download/v3.2.0/app.apk"))
        assertTrue(AppUpdateManager.isAllowedDownloadUrl("https://objects.githubusercontent.com/some-path/app.apk"))
        assertFalse(AppUpdateManager.isAllowedDownloadUrl("http://github.com/Achiever10123/Cashero-app/app.apk"))
        assertFalse(AppUpdateManager.isAllowedDownloadUrl("https://evil.example.com/app.apk"))
    }

    @Test
    fun parsesAndVerifiesSha256Checksum() {
        val temp = File.createTempFile("cashero-test", ".apk")
        try {
            val data = "cashero-sample-payload".toByteArray()
            temp.writeBytes(data)
            val expected = MessageDigest.getInstance("SHA-256")
                .digest(data)
                .joinToString("") { "%02x".format(it) }

            assertEquals(expected, AppUpdateManager.parseSha256Text("$expected  cashero-ai-latest.apk"))
            assertTrue(AppUpdateManager.verifyFileSha256(temp, expected))
            assertFalse(AppUpdateManager.verifyFileSha256(temp, "0".repeat(64)))
        } finally {
            temp.delete()
        }
    }

    @Test
    fun ignoresDraftReleases() {
        val draftJson = """{"tag_name":"v9.9.9","draft":true,"assets":[]}"""
        assertNull(AppUpdateManager.parseReleaseJson(draftJson, "3.1.0", 25))
    }
}
