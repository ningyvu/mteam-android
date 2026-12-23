package com.ningyvu.mteam

import com.ningyvu.mteam.data.model.AppConfig
import com.ningyvu.mteam.data.model.CardRarity
import com.ningyvu.mteam.data.model.groupIntoStacks
import com.ningyvu.mteam.data.remote.MTeamHeaderAndHostInterceptor
import com.ningyvu.mteam.data.remote.MTeamNetworkClient
import com.ningyvu.mteam.data.repository.MTeamCardRepository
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

class MTeamCardRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var cardRepo: MTeamCardRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/pt-card/config" -> MockResponse().setBody(
                    """{"code":"0","data":{"pack":{"cost":150},"decompose":{"n":8,"r":15,"sr":50,"ssr":150}}}"""
                )
                "/api/pt-card/gem/balance" -> MockResponse().setBody(
                    """{"code":"0","data":{"balance":2450}}"""
                )
                "/api/pt-card/summary" -> MockResponse().setBody(
                    """{"code":"0","data":{"rank":"A","guardingFlames":3,"xinwang":2,"totalCards":48,"completedAlbums":1}}"""
                )
                "/api/pt-card/pack/open" -> MockResponse().setBody(
                    """
                    {
                      "code":"0",
                      "data":{
                        "collectionCards":[
                          {"id":"9001","filmId":"douban:1292052","filmName":"肖申克的救赎","year":"1994","rarity":"SSR","title":"ASHES_KING","provenance":"forged","serial":"007"}
                        ]
                      }
                    }
                    """.trimIndent()
                )
                "/api/pt-card/inventory" -> MockResponse().setBody(
                    """
                    {
                      "code":"0",
                      "data":{
                        "total":2,
                        "pageNumber":1,
                        "totalPages":1,
                        "data":[
                          {"id":"101","filmId":"douban:1292052","filmName":"肖申克的救赎","year":"1994","rarity":"N","title":"TORCHBEARER","provenance":"forged"},
                          {"id":"102","filmId":"douban:1292052","filmName":"肖申克的救赎","year":"1994","rarity":"N","title":"ASHES_KING","provenance":"forged"}
                        ]
                      }
                    }
                    """.trimIndent()
                )
                "/api/pt-card/decompose" -> MockResponse().setBody(
                    """{"code":"0","data":{"gained":16,"balance":2466}}"""
                )
                "/api/pt-card/album" -> MockResponse().setBody(
                    """
                    {
                      "code":"0",
                      "data":{
                        "total":1,
                        "pageNumber":1,
                        "totalPages":1,
                        "data":[
                          {
                            "filmId":"douban:1292052",
                            "filmName":"肖申克的救赎",
                            "year":"1994",
                            "slots":{
                              "N":{"title":"傳火","provenance":"forged","count":2},
                              "R":{"title":"星火","provenance":"forged","count":1}
                            }
                          }
                        ]
                      }
                    }
                    """.trimIndent()
                )
                "/api/pt-card/market/stats" -> MockResponse().setBody(
                    """{"code":"0","data":{"vol24h":320,"openOrders":85,"feeBurned24h":1200}}"""
                )
                "/api/pt-card/market/list" -> MockResponse().setBody(
                    """
                    {
                      "code":"0",
                      "data":{
                        "data":[
                          {"filmId":"douban:1292052","filmName":"肖申克的救赎","rarity":"SSR","provenance":"real","lowestAsk":680,"highestBid":550,"vol24h":12}
                        ]
                      }
                    }
                    """.trimIndent()
                )
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()

        val baseUrl = server.url("/").toString().trimEnd('/')
        val cfg = AppConfig(apiKey = "card-test-key", baseUrl = baseUrl)
        val client = OkHttpClient.Builder()
            .addInterceptor(MTeamHeaderAndHostInterceptor { cfg })
            .build()
        cardRepo = MTeamCardRepository(MTeamNetworkClient.createService(baseUrl, client))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun cardsEndpoints_parseConfigBalancePackInventoryAlbumAndMarket() = runTest {
        val cfg = cardRepo.fetchConfig().getOrThrow()
        assertEquals(150L, cfg.packCost)
        assertEquals(50L, cfg.decomposeValue[CardRarity.SR])

        assertEquals(2450L, cardRepo.fetchGemBalance().getOrThrow())

        val summary = cardRepo.fetchSummary().getOrThrow()
        assertEquals(48, summary.totalCards)
        assertEquals(2, summary.xinwang)

        val drawn = cardRepo.openPack(1).getOrThrow()
        assertEquals(1, drawn.size)
        assertEquals(CardRarity.SSR, drawn[0].rarity)
        assertEquals("薪王", drawn[0].title)

        val inv = cardRepo.fetchInventory().getOrThrow()
        val stacks = inv.items.groupIntoStacks()
        assertEquals(1, stacks.size)
        assertEquals(2, stacks[0].count)
        assertEquals("薪王", stacks[0].representative.title)

        val dec = cardRepo.decomposeCards(listOf(101L)).getOrThrow()
        assertEquals(16L, dec.gained)
        assertEquals(2466L, dec.balance)

        val album = cardRepo.fetchAlbum().getOrThrow()
        assertEquals(1, album.entries.size)
        assertEquals(2, album.entries[0].collectedRarityCount)

        val stats = cardRepo.fetchMarketStats().getOrThrow()
        assertEquals(320L, stats.vol24h)

        val listings = cardRepo.fetchMarketList().getOrThrow()
        assertEquals(1, listings.size)
        assertEquals(680L, listings[0].lowestAsk)
        assertTrue(listings[0].rarity == CardRarity.SSR)
    }
}
