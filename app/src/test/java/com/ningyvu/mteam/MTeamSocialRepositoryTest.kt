package com.ningyvu.mteam

import com.ningyvu.mteam.data.model.AppConfig
import com.ningyvu.mteam.data.remote.MTeamHeaderAndHostInterceptor
import com.ningyvu.mteam.data.remote.MTeamNetworkClient
import com.ningyvu.mteam.data.repository.MTeamSocialRepository
import com.ningyvu.mteam.ui.screens.social.SocialTab
import com.ningyvu.mteam.ui.screens.social.isMTeamOrAuthHost
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MTeamSocialRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var socialRepo: MTeamSocialRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/msg/statistic" -> MockResponse().setBody(
                    """{"code":"0","data":{"unMake":3,"count":15}}"""
                )
                "/api/msg/notify/statistic" -> MockResponse().setBody(
                    """{"code":"0","data":{"unMake":4,"count":12}}"""
                )
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()

        val config = AppConfig(
            apiKey = "test-key",
            baseUrl = server.url("/").toString().removeSuffix("/"),
        )
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(MTeamHeaderAndHostInterceptor { config })
            .build()
        val apiService = MTeamNetworkClient.createService(config.baseUrl, okHttp)
        socialRepo = MTeamSocialRepository(apiService)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `fetchMessageStats parses unMake counts for PM and system notifications`() = runTest {
        val stats = socialRepo.fetchMessageStats().getOrThrow()
        assertEquals(3, stats.unreadPm)
        assertEquals(4, stats.unreadSystem)
        assertEquals(7, stats.totalUnread)
        assertEquals(15, stats.totalPm)
        assertEquals(12, stats.totalSystem)
    }

    @Test
    fun `social tabs map to official M-Team web routes`() {
        assertEquals("/message/1", SocialTab.INBOX.webPath)
        assertEquals("/message/-2", SocialTab.SYSTEM.webPath)
        assertEquals("/message/-1", SocialTab.OUTBOX.webPath)
        assertEquals("/friends", SocialTab.FRIENDS.webPath)
    }

    @Test
    fun `in-app host allowlist keeps M-Team in WebView and sends external links to browser`() {
        assertTrue(isMTeamOrAuthHost("kp.m-team.cc", "kp.m-team.cc"))
        assertTrue(isMTeamOrAuthHost("next.m-team.cc", "kp.m-team.cc"))
        assertTrue(isMTeamOrAuthHost("kp.m-team.io", "kp.m-team.cc"))
        assertTrue(isMTeamOrAuthHost("challenges.cloudflare.com", "kp.m-team.cc"))
        assertFalse(isMTeamOrAuthHost("movie.douban.com", "kp.m-team.cc"))
        assertFalse(isMTeamOrAuthHost("www.imdb.com", "kp.m-team.cc"))
    }
}
