package com.ningyvu.mteam

import com.ningyvu.mteam.data.model.AppConfig
import com.ningyvu.mteam.data.model.MessageBoxType
import com.ningyvu.mteam.data.remote.MTeamHeaderAndHostInterceptor
import com.ningyvu.mteam.data.remote.MTeamNetworkClient
import com.ningyvu.mteam.data.repository.MTeamSocialRepository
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
    private val capturedBodies = mutableListOf<Pair<String, String>>()

    @Before
    fun setUp() {
        capturedBodies.clear()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                capturedBodies.add(path to body)
                return when (path) {
                    "/api/msg/statistic" -> MockResponse().setBody(
                        """{"code":"0","data":{"unMake":3,"count":15}}"""
                    )
                    "/api/msg/notify/statistic" -> MockResponse().setBody(
                        """{"code":"0","data":{"unMake":2,"count":8}}"""
                    )
                    "/api/msg/boxList" -> MockResponse().setBody(
                        """{"code":"0","data":[{"id":"10","name":"重要私信"}]}"""
                    )
                    "/api/msg/search" -> MockResponse().setBody(
                        """
                        {
                          "code":"0",
                          "data":{
                            "total":2,
                            "pageNumber":1,
                            "totalPages":1,
                            "data":[
                              {"id":"501","title":"欢迎加入","sender":"0","receiver":"10001","unread":true,"createdDate":"2026-12-27 10:00:00","location":1},
                              {"id":"502","title":"求续种","sender":"20002","receiver":"10001","unread":false,"answered":true,"createdDate":"2026-12-26 09:30:00","location":1}
                            ]
                          }
                        }
                        """.trimIndent()
                    )
                    "/api/msg/read" -> MockResponse().setBody(
                        """
                        {
                          "code":"0",
                          "data":{
                            "id":"502",
                            "title":"求续种",
                            "sender":"20002",
                            "receiver":"10001",
                            "unread":true,
                            "createdDate":"2026-12-26 09:30:00",
                            "location":1,
                            "context":"[b]请问能帮忙补个种吗？[/b]"
                          }
                        }
                        """.trimIndent()
                    )
                    "/api/msg/markRead" -> MockResponse().setBody("""{"code":"0","data":null}""")
                    "/api/msg/delete" -> MockResponse().setBody("""{"code":"0","data":null}""")
                    "/api/msg/send" -> MockResponse().setBody("""{"code":"0","data":null}""")
                    "/api/msg/reply" -> MockResponse().setBody("""{"code":"0","data":null}""")
                    "/api/friends/getFriends" -> MockResponse().setBody(
                        """{"code":"0","data":[{"id":"1","userid":"10001","friendid":"20002"}]}"""
                    )
                    "/api/friends/addFriend" -> MockResponse().setBody("""{"code":"0","data":null}""")
                    "/api/friends/removeFriend" -> MockResponse().setBody("""{"code":"0","data":null}""")
                    "/api/friends/getBlocks" -> MockResponse().setBody(
                        """{"code":"0","data":[{"id":"2","userid":"10001","blockid":"30003"}]}"""
                    )
                    "/api/friends/addBlock" -> MockResponse().setBody("""{"code":"0","data":null}""")
                    "/api/friends/removeBlock" -> MockResponse().setBody("""{"code":"0","data":null}""")
                    "/api/member/base" -> MockResponse().setBody(
                        """{"code":"0","data":{"id":"40004","username":"charlie","avatarUrl":"https://img.m-team.cc/a.png","lastBrowse":"2026-12-27 08:00:00"}}"""
                    )
                    "/api/member/bases" -> MockResponse().setBody(
                        """
                        {
                          "code":"0",
                          "data":{
                            "10001":{"id":"10001","username":"me_user"},
                            "20002":{"id":"20002","username":"alice","avatarUrl":"https://img.m-team.cc/alice.png","lastBrowse":"2026-12-27 12:00:00","title":"保种达人"},
                            "30003":{"id":"30003","username":"spammer","lastBrowse":"2026-12-20 01:00:00"}
                          }
                        }
                        """.trimIndent()
                    )
                    else -> MockResponse().setResponseCode(404)
                }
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
        assertEquals(2, stats.unreadSystem)
        assertEquals(5, stats.totalUnread)
        assertEquals(15, stats.totalPm)
        assertEquals(8, stats.totalSystem)
    }

    @Test
    fun `searchMessages enriches sender and receiver usernames via member bases`() = runTest {
        val page = socialRepo.searchMessages(boxId = MessageBoxType.INBOX.boxId).getOrThrow()
        assertEquals(2, page.items.size)

        val sysMsg = page.items[0]
        assertTrue(sysMsg.isSystem)
        assertEquals("系统通知", sysMsg.senderName)
        assertEquals("me_user", sysMsg.receiverName)
        assertTrue(sysMsg.unread)

        val pm = page.items[1]
        assertFalse(pm.isSystem)
        assertEquals("alice", pm.senderName)
        assertEquals("me_user", pm.receiverName)
        assertTrue(pm.answered)

        val searchReqBody = capturedBodies.first { it.first == "/api/msg/search" }.second
        assertTrue(searchReqBody.contains("name=\"box\""))
        assertTrue(searchReqBody.contains("1"))
    }

    @Test
    fun `readMessage parses context field and markRead send reply delete pass expected parts`() = runTest {
        val detail = socialRepo.readMessage(502L).getOrThrow()
        assertEquals("[b]请问能帮忙补个种吗？[/b]", detail.context)
        assertEquals("alice", detail.senderName)

        assertTrue(socialRepo.markMessagesRead(listOf(501L, 502L)).isSuccess)
        val markBody = capturedBodies.first { it.first == "/api/msg/markRead" }.second
        assertTrue(markBody.contains("501,502"))

        assertTrue(socialRepo.sendMessage(20002L, "你好", "测试正文", saveToOutbox = true).isSuccess)
        val sendBody = capturedBodies.first { it.first == "/api/msg/send" }.second
        assertTrue(sendBody.contains("20002"))
        assertTrue(sendBody.contains("saveMsg"))

        assertTrue(socialRepo.replyMessage(502L, 20002L, "Re: 求续种", "已补种", saveToOutbox = false).isSuccess)
        val replyBody = capturedBodies.first { it.first == "/api/msg/reply" }.second
        assertTrue(replyBody.contains("name=\"refId\""))
        assertTrue(replyBody.contains("502"))
        assertFalse(replyBody.contains("saveMsg"))

        assertTrue(socialRepo.deleteMessages(listOf(502L)).isSuccess)
        val delBody = capturedBodies.first { it.first == "/api/msg/delete" }.second
        assertTrue(delBody.contains("502"))
    }

    @Test
    fun `friends blocks and member lookup resolve user profiles cleanly`() = runTest {
        val friends = socialRepo.fetchFriends().getOrThrow()
        assertEquals(1, friends.size)
        assertEquals(20002L, friends[0].memberId)
        assertEquals("alice", friends[0].username)
        assertEquals("保种达人", friends[0].title)
        assertEquals("https://img.m-team.cc/alice.png", friends[0].avatarUrl)

        val blocks = socialRepo.fetchBlocks().getOrThrow()
        assertEquals(1, blocks.size)
        assertEquals(30003L, blocks[0].memberId)
        assertEquals("spammer", blocks[0].username)

        assertTrue(socialRepo.addFriend(40004L).isSuccess)
        assertTrue(socialRepo.removeFriend(20002L).isSuccess)
        assertTrue(socialRepo.addBlock(30003L).isSuccess)
        assertTrue(socialRepo.removeBlock(30003L).isSuccess)

        val lookedUp = socialRepo.lookupMember(40004L).getOrThrow()
        assertEquals("charlie", lookedUp.username)

        val boxes = socialRepo.fetchCustomBoxes().getOrThrow()
        assertEquals(1, boxes.size)
        assertEquals("重要私信", boxes[0].name)
    }
}
