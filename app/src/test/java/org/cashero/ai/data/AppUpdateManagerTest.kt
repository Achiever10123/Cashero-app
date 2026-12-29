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
              "tag_name": "v1.1.0",
              "name": "Cashero AI 1.1.0",
              "body": "Faster PIN unlock — smoother animations",
              "html_url": "https://github.com/Achiever10123/Cashero-app/releases/tag/v1.1.0",
              "draft": false,
              "assets": [
                {
                  "name": "cashero-ai-1.1.0.apk",
                  "browser_download_url": "https://github.com/Achiever10123/Cashero-app/releases/download/v1.1.0/cashero-ai-1.1.0.apk",
                  "size": 12000000
                },
                {
                  "name": "cashero-ai-latest.apk",
                  "browser_download_url": "https://github.com/Achiever10123/Cashero-app/releases/download/v1.1.0/cashero-ai-latest.apk",
                  "size": 12582912
                },
                {
                  "name": "cashero-ai-latest.apk.sha256",
                  "browser_download_url": "https://github.com/Achiever10123/Cashero-app/releases/download/v1.1.0/cashero-ai-latest.apk.sha256",
                  "size": 90
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateManager.parseReleaseJson(sampleJson, "1.0.0", 1)
        assertNotNull(info)
        assertTrue(info!!.isUpdateAvailable)
        assertEquals("v1.1.0", info.latestTag)
        assertEquals("cashero-ai-latest.apk", info.apkName)
        assertEquals("12.0 MB", AppUpdateManager.formatBytes(info.apkSizeBytes))
        assertTrue(info.sha256Url!!.endsWith("cashero-ai-latest.apk.sha256"))
        assertFalse(info.releaseNotes.contains("\u2014"))
    }

    @Test
    fun detectsSameVersionAsUpToDateAndNewerBuildNumberAsUpdate() {
        assertFalse(AppUpdateManager.isRemoteNewer("v1.0.0", "", "1.0.0", 1))
        assertFalse(AppUpdateManager.isRemoteNewer("v0.9.9", "", "1.0.0", 1))
        assertTrue(AppUpdateManager.isRemoteNewer("v1.0.1", "", "1.0.0", 1))
        assertTrue(AppUpdateManager.isRemoteNewer("v1.0.0+2", "", "1.0.0", 1))
        assertTrue(AppUpdateManager.isRemoteNewer("latest", "Cashero AI 1.0.0 build 3", "1.0.0", 1))
    }

    @Test
    fun enforcesHttpsGitHubHostAllowlist() {
        assertTrue(AppUpdateManager.isAllowedDownloadUrl("https://github.com/Achiever10123/Cashero-app/releases/download/v1.1.0/app.apk"))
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
        assertNull(AppUpdateManager.parseReleaseJson(draftJson, "1.0.0", 1))
    }

    @Test
    fun sanitizesLegacyReleaseTitleAndNotes() {
        val legacyNotes = """
            Direct install APK for **Cashero AI v1.2.0** (build `13`, commit `abc1234`).

            ### Release Info
            - **Version:** `v1.2.0` (build `13`, run `#13`)
            - **Published:** 2026-12-29 10:20:30 UTC
            - **Built:** Dec 29, 2026 10:18 UTC (`2026-12-29T10:18:00Z`)
            - **Trigger:** `push` on `main`
            - **Latest commit:** Fix PDF import (`abc1234`) by Achiever
            - **Commit time:** 2026-12-29 10:15:00 +0000
            - **APK size:** 14.2 MB
            - **SHA-256:** `deadbeef1234567890`
            - **Signing SHA-1:** `AA:BB:CC:DD`
            - **Warning:** Signed with fallback debug key
            - **Direct download:** https://github.com/Achiever10123/Cashero-app/releases/latest/download/cashero-ai-latest.apk
            - **Workflow run:** https://github.com/Achiever10123/Cashero-app/actions/runs/999

            ### What Changed
            - Fix PDF statement parsing (`abc1234`)
            - Rename Ask Intel to Ask AI (`def5678`)

            ### How to install on Android
            1. Open Cashero AI and tap **Update** in Settings.
            2. Allow installs from your browser when prompted.
            3. Tap **Install**.
        """.trimIndent()

        val title = AppUpdateManager.sanitizeReleaseTitle("Cashero AI v1.2.0 (build 13)", "v1.2.0")
        assertEquals("Cashero AI v1.2.0", title)

        val cleaned = AppUpdateManager.sanitizeReleaseNotes(legacyNotes)
        assertTrue(cleaned.contains("### What Changed"))
        assertTrue(cleaned.contains("- Fix PDF statement parsing"))
        assertTrue(cleaned.contains("- Rename Ask Intel to Ask AI"))
        assertTrue(cleaned.contains("- **Version:** `v1.2.0`"))
        assertTrue(cleaned.contains("- **Released:** 2026-12-29"))
        assertTrue(cleaned.contains("- **APK size:** 14.2 MB"))
        assertTrue(cleaned.contains("- **Warning:** Signed with fallback debug key"))

        assertFalse(cleaned.contains("build", ignoreCase = true))
        assertFalse(cleaned.contains("run #", ignoreCase = true))
        assertFalse(cleaned.contains("SHA-256", ignoreCase = true))
        assertFalse(cleaned.contains("SHA-1", ignoreCase = true))
        assertFalse(cleaned.contains("Signing SHA-1", ignoreCase = true))
        assertFalse(cleaned.contains("How to install", ignoreCase = true))
        assertFalse(cleaned.contains("Workflow run", ignoreCase = true))
        assertFalse(cleaned.contains("Direct download", ignoreCase = true))
        assertFalse(cleaned.contains("Latest commit", ignoreCase = true))
        assertFalse(cleaned.contains("Commit time", ignoreCase = true))
        assertFalse(cleaned.contains("Trigger", ignoreCase = true))
        assertFalse(cleaned.contains("abc1234"))
        assertFalse(cleaned.contains("def5678"))
    }
}
