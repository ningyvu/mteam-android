package com.ningyvu.mteam

import com.ningyvu.mteam.data.remote.AppUpdateService
import com.ningyvu.mteam.data.remote.UpdateCheckResult
import com.ningyvu.mteam.util.SemVer
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppUpdateServiceTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun semVer_comparesPreReleasesAndStablesCorrectly() {
        assertTrue(SemVer.isNewer("v0.1.0-dev.2", "0.1.0-dev.1"))
        assertTrue(SemVer.isNewer("v0.1.0-dev.10", "0.1.0-dev.2"))
        assertTrue(SemVer.isNewer("v0.1.0", "0.1.0-dev.10"))
        assertTrue(SemVer.isNewer("v0.2.0-dev.1", "0.1.0"))
        assertFalse(SemVer.isNewer("v0.1.0-dev.3", "0.1.0-dev.3"))
        assertFalse(SemVer.isNewer("v0.1.0-dev.3", "0.1.0-dev.3-debug"))
        assertFalse(SemVer.isNewer("v0.1.0-dev.2", "0.1.0"))
    }

    @Test
    fun checkForUpdate_respectsIncludePrereleaseToggle() = runTest {
        val releasesJson = """
            [
              {
                "tag_name": "v0.1.0-dev.4",
                "name": "v0.1.0-dev.4",
                "body": "新增功能",
                "draft": false,
                "prerelease": true,
                "published_at": "2026-12-23T19:00:00Z",
                "html_url": "https://github.com/ningyvu/mteam-android/releases/tag/v0.1.0-dev.4",
                "assets": [
                  {
                    "name": "mteam-android-v0.1.0-dev.4-release.apk",
                    "browser_download_url": "https://github.com/ningyvu/mteam-android/releases/download/v0.1.0-dev.4/mteam-android-v0.1.0-dev.4-release.apk",
                    "size": 1810000,
                    "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                  }
                ]
              },
              {
                "tag_name": "v0.0.9",
                "name": "v0.0.9",
                "body": "旧正式版",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/ningyvu/mteam-android/releases/tag/v0.0.9",
                "assets": [
                  {
                    "name": "mteam-android-v0.0.9-release.apk",
                    "browser_download_url": "https://github.com/ningyvu/mteam-android/releases/download/v0.0.9/mteam-android-v0.0.9-release.apk",
                    "size": 1700000
                  }
                ]
              }
            ]
        """.trimIndent()

        server.enqueue(MockResponse().setBody(releasesJson))
        server.enqueue(MockResponse().setBody(releasesJson))

        val service = AppUpdateService(releasesApiUrl = server.url("/releases").toString())

        // With pre-releases enabled -> detects v0.1.0-dev.4
        val withPre = service.checkForUpdate(currentVersion = "0.1.0-dev.3", includePrerelease = true).getOrThrow()
        assertTrue(withPre is UpdateCheckResult.UpdateAvailable)
        val release = (withPre as UpdateCheckResult.UpdateAvailable).release
        assertEquals("v0.1.0-dev.4", release.tagName)
        assertTrue(release.isPrerelease)
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", release.expectedSha256)

        // With pre-releases disabled -> ignores v0.1.0-dev.4, v0.0.9 is older than 0.1.0-dev.3 -> UpToDate
        val stableOnly = service.checkForUpdate(currentVersion = "0.1.0-dev.3", includePrerelease = false).getOrThrow()
        assertTrue(stableOnly is UpdateCheckResult.UpToDate)
        assertEquals("v0.0.9", (stableOnly as UpdateCheckResult.UpToDate).latestTag)
    }
}
