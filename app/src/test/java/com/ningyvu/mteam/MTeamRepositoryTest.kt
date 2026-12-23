package com.ningyvu.mteam

import com.ningyvu.mteam.data.model.AppConfig
import com.ningyvu.mteam.data.model.DiscountFilter
import com.ningyvu.mteam.data.model.DiscountType
import com.ningyvu.mteam.data.model.DownloadStatus
import com.ningyvu.mteam.data.model.TopSection
import com.ningyvu.mteam.data.model.TorrentTag
import com.ningyvu.mteam.data.remote.MTeamHeaderAndHostInterceptor
import com.ningyvu.mteam.data.remote.MTeamNetworkClient
import com.ningyvu.mteam.data.repository.MTeamRepository
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MTeamRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: MTeamRepository
    private val capturedHeaders = mutableListOf<Pair<String?, String?>>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                capturedHeaders.add(request.getHeader("x-api-key") to request.getHeader("User-Agent"))
                return when (request.path) {
                    "/api/member/profile" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "message": "SUCCESS",
                          "data": {
                            "username": "tester_mt",
                            "memberCount": {
                              "uploaded": "1099511627776",
                              "downloaded": "274877906944",
                              "shareRate": "4.0",
                              "bonus": "123456.78"
                            },
                            "memberStatus": {
                              "lastBrowse": "2026-12-23 18:00:00"
                            }
                          }
                        }
                        """.trimIndent()
                    )
                    "/api/tracker/mybonus" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "data": { "formulaParams": { "finalBs": "42.75" } }
                        }
                        """.trimIndent()
                    )
                    "/api/tracker/myPeerStatistics" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "data": { "seederSize": "549755813888" }
                        }
                        """.trimIndent()
                    )
                    "/api/torrent/categoryList" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "message": "SUCCESS",
                          "data": {
                            "list": [
                              { "id": "100", "order": "1", "nameChs": "电影", "parent": null },
                              { "id": "401", "order": "1", "nameChs": "电影/SD", "parent": "100" },
                              { "id": "419", "order": "2", "nameChs": "电影/HD", "parent": "100" },
                              { "id": "115", "order": "99", "nameChs": "AV(有码)", "parent": null },
                              { "id": "410", "order": "1", "nameChs": "AV(有码)/HD", "parent": "115" }
                            ],
                            "movie": ["401", "419"],
                            "adult": ["410"]
                          }
                        }
                        """.trimIndent()
                    )
                    "/api/torrent/search" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "data": {
                            "pageNumber": "1",
                            "pageSize": "30",
                            "total": "2",
                            "totalPages": "1",
                            "data": [
                              {
                                "id": "1001",
                                "name": "Interstellar.2014.2160p.UHD.BluRay.HDR.HEVC-MTeam",
                                "smallDescr": "星际穿越 4K 中字",
                                "size": "64424509440",
                                "createdDate": "2026-12-23 17:00:00",
                                "doubanRating": "9.4",
                                "imdbRating": "8.7",
                                "collection": true,
                                "labelsNew": ["中字", "官方"],
                                "imageList": ["https://img.example.com/1.jpg"],
                                "status": {
                                  "seeders": "128",
                                  "leechers": "14",
                                  "comments": "5",
                                  "discount": "FREE",
                                  "discountEndTime": "2026-12-30 17:00:00",
                                  "toppingLevel": "0"
                                }
                              },
                              {
                                "id": "1002",
                                "name": "Dune.Part.Two.1080p.WEB-DL.H265",
                                "smallDescr": "沙丘2",
                                "size": "10737418240",
                                "collection": false,
                                "status": {
                                  "seeders": "50",
                                  "leechers": "3",
                                  "discount": "NORMAL",
                                  "toppingLevel": "1",
                                  "toppingEndTime": "2026-12-25 12:00:00"
                                }
                              }
                            ]
                          }
                        }
                        """.trimIndent()
                    )
                    "/api/tracker/queryHistory" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "data": {
                            "historyMap": {
                              "1001": { "timesCompleted": "1" }
                            },
                            "peerMap": {
                              "1002": { "left": "5000" }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                    "/api/torrent/detail" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "data": {
                            "id": "1001",
                            "name": "Interstellar.2014.2160p",
                            "descr": "[img]https://img.example.com/screen.jpg[/img]\n[b]剧情简介[/b]"
                          }
                        }
                        """.trimIndent()
                    )
                    "/api/torrent/genDlToken" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "data": "https://api.m-team.cc/api/rss/dlv2?sign=abc"
                        }
                        """.trimIndent()
                    )
                    "/api/torrent/collection" -> MockResponse().setBody("""{"code": "0", "message": "SUCCESS"}""")
                    "/api/comment/fetchList" -> MockResponse().setBody(
                        """
                        {
                          "code": "0",
                          "data": {
                            "pageNumber": 1,
                            "pageSize": 20,
                            "total": 1,
                            "totalPages": 1,
                            "data": [
                              {
                                "id": "c1",
                                "author": "alice",
                                "text": "画质非常棒！",
                                "createdDate": "2026-12-23 17:30:00"
                              }
                            ]
                          }
                        }
                        """.trimIndent()
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()

        val baseUrl = server.url("/").toString().trimEnd('/')
        val config = AppConfig(
            apiKey = "test-secret-key",
            baseUrl = baseUrl,
            userAgent = "CustomTestUA/1.0",
        )
        val client = OkHttpClient.Builder()
            .addInterceptor(MTeamHeaderAndHostInterceptor { config })
            .build()
        val apiService = MTeamNetworkClient.createService(baseUrl, client)
        repository = MTeamRepository(apiService)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun fetchMemberProfile_combinesProfileBonusAndSeedingSize() = runTest {
        val result = repository.fetchMemberProfile()
        assertTrue(result.isSuccess)
        val profile = result.getOrThrow()
        assertEquals("tester_mt", profile.username)
        assertEquals(1099511627776L, profile.uploadedBytes)
        assertEquals(274877906944L, profile.downloadedBytes)
        assertEquals(4.0, profile.shareRate, 0.001)
        assertEquals(123456.78, profile.bonus, 0.001)
        assertEquals(42.75, profile.bonusPerHour!!, 0.001)
        assertEquals(549755813888L, profile.seedingSizeBytes)
        assertTrue(capturedHeaders.all { it.first == "test-secret-key" && it.second == "CustomTestUA/1.0" })
    }

    @Test
    fun fetchCategoryTree_parsesTwoLevelParentChildAndAdultFlags() = runTest {
        val tree = repository.fetchCategoryTree().getOrThrow()
        val movieGroup = tree.normalParents.first { it.id == "100" }
        assertEquals("电影", movieGroup.name)
        assertEquals("movie", movieGroup.mode)
        assertEquals(2, movieGroup.children.size)
        assertEquals("SD", movieGroup.children[0].name)
        assertEquals("HD", movieGroup.children[1].name)
        assertEquals("电影/HD", tree.nameById["419"])

        val adultGroup = tree.adultParents.first { it.id == "115" }
        assertTrue(adultGroup.isAdult)

        val adultAllQuery = tree.resolveQuery(TopSection.ADULT, null, null)
        assertEquals("adult", adultAllQuery.mode)
        assertTrue(adultAllQuery.categories.isEmpty())

        val adultSubQuery = tree.resolveQuery(TopSection.ADULT, "115", "410")
        assertEquals("adult", adultSubQuery.mode)
        assertEquals(listOf("410"), adultSubQuery.categories)
    }

    @Test
    fun searchTorrents_parsesDiscountsTagsAndDownloadHistory() = runTest {
        val result = repository.searchTorrents(
            mode = "movie",
            categories = listOf("419"),
            keyword = "Interstellar",
            discountFilter = DiscountFilter.FREE,
        )
        assertTrue(result.isSuccess)
        val page = result.getOrThrow()
        assertEquals(2, page.items.size)

        val first = page.items[0]
        assertEquals("1001", first.id)
        assertEquals(DiscountType.FREE, first.discount)
        assertEquals(DownloadStatus.COMPLETED, first.downloadStatus)
        assertTrue(first.isCollected)
        assertTrue(first.tags.contains(TorrentTag.FOUR_K))
        assertTrue(first.tags.contains(TorrentTag.CHINESE))
        assertTrue(first.tags.contains(TorrentTag.OFFICIAL))

        val second = page.items[1]
        assertTrue(second.isTop)
        assertEquals(DiscountType.FREE, second.discount) // toppingLevel=1 promotes to FREE
        assertEquals(DownloadStatus.DOWNLOADING, second.downloadStatus)
    }

    @Test
    fun detailDownloadTokenCollectionAndComments_succeed() = runTest {
        val detail = repository.fetchTorrentDetail("1001").getOrThrow()
        assertTrue(detail.descr.contains("剧情简介"))

        val dlUrl = repository.generateDownloadUrl("1001").getOrThrow()
        assertEquals("https://api.m-team.cc/api/rss/dlv2?sign=abc", dlUrl)

        assertTrue(repository.toggleCollection("1001", true).isSuccess)

        val comments = repository.fetchComments("1001").getOrThrow()
        assertEquals(1, comments.comments.size)
        assertEquals("alice", comments.comments[0].author)
    }
}
