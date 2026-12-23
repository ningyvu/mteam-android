package com.ningyvu.mteam.data.repository

import com.ningyvu.mteam.data.model.CardAlbumPage
import com.ningyvu.mteam.data.model.CardAlbumRedeemRequest
import com.ningyvu.mteam.data.model.CardAlbumRedeemResult
import com.ningyvu.mteam.data.model.CardAlbumSearchRequest
import com.ningyvu.mteam.data.model.CardConfigInfo
import com.ningyvu.mteam.data.model.CardDecomposeRequest
import com.ningyvu.mteam.data.model.CardDecomposeResult
import com.ningyvu.mteam.data.model.CardInventoryPage
import com.ningyvu.mteam.data.model.CardInventoryRequest
import com.ningyvu.mteam.data.model.CardMarketBuyRequest
import com.ningyvu.mteam.data.model.CardMarketCancelRequest
import com.ningyvu.mteam.data.model.CardMarketListing
import com.ningyvu.mteam.data.model.CardMarketOrder
import com.ningyvu.mteam.data.model.CardMarketSearchRequest
import com.ningyvu.mteam.data.model.CardMarketSellRequest
import com.ningyvu.mteam.data.model.CardMarketStats
import com.ningyvu.mteam.data.model.CardMechanismUseRequest
import com.ningyvu.mteam.data.model.CardOrderbook
import com.ningyvu.mteam.data.model.CardOrderbookRequest
import com.ningyvu.mteam.data.model.CardPackOpenRequest
import com.ningyvu.mteam.data.model.CardPageRequest
import com.ningyvu.mteam.data.model.CardRarity
import com.ningyvu.mteam.data.model.CardSummaryInfo
import com.ningyvu.mteam.data.model.MTeamApiEnvelope
import com.ningyvu.mteam.data.model.MTeamApiException
import com.ningyvu.mteam.data.model.MechanismCardItem
import com.ningyvu.mteam.data.model.MechanismUseResult
import com.ningyvu.mteam.data.model.PtCardItem
import com.ningyvu.mteam.data.model.arrayOrEmpty
import com.ningyvu.mteam.data.model.asIntOrZero
import com.ningyvu.mteam.data.model.asLongOrZero
import com.ningyvu.mteam.data.model.asStringOrNull
import com.ningyvu.mteam.data.model.parseAlbumEntry
import com.ningyvu.mteam.data.model.parseCardConfig
import com.ningyvu.mteam.data.model.parseCardSummary
import com.ningyvu.mteam.data.model.parseMarketListing
import com.ningyvu.mteam.data.model.parseMarketOrder
import com.ningyvu.mteam.data.model.parseMarketStats
import com.ningyvu.mteam.data.model.parseMechanismCard
import com.ningyvu.mteam.data.model.parseOrderbook
import com.ningyvu.mteam.data.model.parsePtCardItem
import com.ningyvu.mteam.data.model.str
import com.ningyvu.mteam.data.remote.MTeamApiService
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException
import java.io.IOException

class MTeamCardRepository(
    private val apiService: MTeamApiService,
) {
    suspend fun fetchConfig(): Result<CardConfigInfo> = runCardApi("获取集卡配置") {
        val obj = apiService.fetchCardConfig().requireObject("获取集卡配置")
        obj.parseCardConfig()
    }

    suspend fun fetchGemBalance(): Result<Long> = runCardApi("获取灰烬余额") {
        val obj = apiService.fetchCardGemBalance().requireObject("获取灰烬余额")
        obj["balance"].asLongOrZero()
    }

    suspend fun fetchSummary(): Result<CardSummaryInfo> = runCardApi("获取集卡总览") {
        val obj = apiService.fetchCardSummary().requireObject("获取集卡总览")
        obj.parseCardSummary()
    }

    suspend fun openPack(count: Int): Result<List<PtCardItem>> = runCardApi("开卡包") {
        val env = apiService.openCardPack(CardPackOpenRequest(count = count))
        if (!env.isSuccess) {
            throw MTeamApiException("开卡包失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
        val rawArray: JsonArray = when (val d = env.data) {
            is JsonArray -> d
            is JsonObject -> {
                val arr = d["collectionCards"] as? JsonArray
                    ?: d["cards"] as? JsonArray
                    ?: d["data"] as? JsonArray
                arr ?: JsonArray(emptyList())
            }
            else -> JsonArray(emptyList())
        }
        rawArray.mapNotNull { (it as? JsonObject)?.parsePtCardItem() }
    }

    suspend fun fetchInventory(
        pageNumber: Int = 1,
        pageSize: Int = 100,
        keyword: String = "",
        filmId: String? = null,
        rarity: CardRarity? = null,
        provenance: String? = null,
    ): Result<CardInventoryPage> = runCardApi("获取卡片背包") {
        val obj = apiService.fetchCardInventory(
            CardInventoryRequest(
                pageNumber = pageNumber,
                pageSize = pageSize,
                keyword = keyword.trim().takeIf { it.isNotEmpty() },
                filmId = filmId,
                rarity = rarity?.code,
                provenance = provenance?.takeIf { it.isNotBlank() && it != "all" },
            )
        ).requireObject("获取卡片背包")
        val items = obj.arrayOrEmpty("data").mapNotNull { (it as? JsonObject)?.parsePtCardItem() }
        CardInventoryPage(
            items = items,
            total = obj["total"].asIntOrZero().coerceAtLeast(items.size),
            pageNumber = obj["pageNumber"].asIntOrZero().coerceAtLeast(pageNumber),
            totalPages = obj["totalPages"].asIntOrZero().coerceAtLeast(1),
        )
    }

    suspend fun decomposeCards(cardIds: List<Long>): Result<CardDecomposeResult> = runCardApi("分解卡片") {
        val obj = apiService.decomposeCards(CardDecomposeRequest(cardIds = cardIds))
            .requireObject("分解卡片")
        CardDecomposeResult(
            gained = obj["gained"].asLongOrZero(),
            balance = obj["balance"]?.asLongOrZero(),
        )
    }

    suspend fun fetchAlbum(
        pageNumber: Int = 1,
        pageSize: Int = 50,
    ): Result<CardAlbumPage> = runCardApi("获取卡册图鉴") {
        val obj = apiService.fetchCardAlbum(
            CardAlbumSearchRequest(pageNumber = pageNumber, pageSize = pageSize)
        ).requireObject("获取卡册图鉴")
        val entries = obj.arrayOrEmpty("data").mapNotNull { (it as? JsonObject)?.parseAlbumEntry() }
        CardAlbumPage(
            entries = entries,
            total = obj["total"].asIntOrZero().coerceAtLeast(entries.size),
            pageNumber = obj["pageNumber"].asIntOrZero().coerceAtLeast(pageNumber),
            totalPages = obj["totalPages"].asIntOrZero().coerceAtLeast(1),
        )
    }

    suspend fun redeemAlbum(filmId: String): Result<CardAlbumRedeemResult> = runCardApi("领取图鉴奖励") {
        // Fetch user's cards for this film and pick one card per rarity (N, R, SR, SSR, UR)
        val invObj = apiService.fetchCardInventory(
            CardInventoryRequest(filmId = filmId, pageNumber = 1, pageSize = 200)
        ).requireObject("查询图鉴所需卡片")
        val cards = invObj.arrayOrEmpty("data").mapNotNull { (it as? JsonObject)?.parsePtCardItem() }
        val chosenIds = CardRarity.ascendingOrder.map { r ->
            cards.firstOrNull { it.rarity == r }?.numericId
                ?: throw MTeamApiException("缺少 ${r.code} 稀有度卡片，无法完成图鉴兑换")
        }
        val redeemObj = apiService.redeemCardAlbum(
            CardAlbumRedeemRequest(filmId = filmId, cardIds = chosenIds)
        ).requireObject("领取图鉴奖励")
        CardAlbumRedeemResult(
            filmId = redeemObj.str("filmId") ?: filmId,
            ashGained = redeemObj["ashGained"].asLongOrZero(),
            xinwangCount = redeemObj["xinwangCount"].asIntOrZero(),
        )
    }

    suspend fun fetchMechanisms(): Result<List<MechanismCardItem>> = runCardApi("获取道具卡") {
        val env = apiService.fetchCardMechanisms()
        if (!env.isSuccess) {
            throw MTeamApiException("获取道具卡失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
        val arr = when (val d = env.data) {
            is JsonArray -> d
            is JsonObject -> d.arrayOrEmpty("data")
            else -> JsonArray(emptyList())
        }
        arr.mapNotNull { (it as? JsonObject)?.parseMechanismCard() }
            .filter { it.usedAt.isNullOrBlank() }
    }

    suspend fun useMechanism(cardId: Long): Result<MechanismUseResult> = runCardApi("使用道具卡") {
        val obj = apiService.useCardMechanism(CardMechanismUseRequest(cardId = cardId))
            .requireObject("使用道具卡")
        MechanismUseResult(
            type = obj.str("type"),
            manaGained = obj["manaGained"]?.asLongOrZero()?.takeIf { it > 0L },
            vipUntil = obj.str("vipUntil"),
        )
    }

    suspend fun fetchMarketStats(): Result<CardMarketStats> = runCardApi("获取市场行情统计") {
        val obj = apiService.fetchCardMarketStats().requireObject("获取市场行情统计")
        obj.parseMarketStats()
    }

    suspend fun fetchMarketList(
        pageNumber: Int = 1,
        pageSize: Int = 40,
        keyword: String = "",
        rarity: CardRarity? = null,
        provenance: String? = null,
    ): Result<List<CardMarketListing>> = runCardApi("获取市场列表") {
        val obj = apiService.fetchCardMarketList(
            CardMarketSearchRequest(
                pageNumber = pageNumber,
                pageSize = pageSize,
                keyword = keyword.trim().takeIf { it.isNotEmpty() },
                rarity = rarity?.code,
                provenance = provenance?.takeIf { it.isNotBlank() && it != "all" },
            )
        ).requireObject("获取市场列表")
        obj.arrayOrEmpty("data").mapNotNull { (it as? JsonObject)?.parseMarketListing() }
    }

    suspend fun fetchOrderbook(
        filmId: String,
        rarity: CardRarity,
        provenance: String,
    ): Result<CardOrderbook> = runCardApi("获取市场盘口") {
        val obj = apiService.fetchCardOrderbook(
            CardOrderbookRequest(filmId = filmId, rarity = rarity.code, provenance = provenance)
        ).requireObject("获取市场盘口")
        obj.parseOrderbook()
    }

    suspend fun buyMarketOrder(
        orderId: Long? = null,
        filmId: String? = null,
        rarity: CardRarity? = null,
        provenance: String? = null,
        price: Long? = null,
    ): Result<Unit> = runCardApi("购买卡片") {
        val env = apiService.buyMarketCard(
            CardMarketBuyRequest(
                orderId = orderId,
                filmId = filmId,
                rarity = rarity?.code,
                provenance = provenance,
                price = price,
            )
        )
        if (!env.isSuccess) {
            throw MTeamApiException("购买卡片失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun sellCard(cardId: Long, netPrice: Long): Result<Unit> = runCardApi("上架出售") {
        val env = apiService.sellMarketCard(CardMarketSellRequest(cardId = cardId, netPrice = netPrice))
        if (!env.isSuccess) {
            throw MTeamApiException("上架出售失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun fetchMyOrders(): Result<List<CardMarketOrder>> = runCardApi("获取我的挂单") {
        val obj = apiService.fetchMyMarketOrders(CardPageRequest(pageNumber = 1, pageSize = 50))
            .requireObject("获取我的挂单")
        obj.arrayOrEmpty("data")
            .mapNotNull { (it as? JsonObject)?.parseMarketOrder() }
            .filter { it.status == "open" || it.status == "partial" || it.status.isBlank() }
    }

    suspend fun cancelOrder(orderId: Long): Result<Unit> = runCardApi("撤销挂单") {
        val env = apiService.cancelMarketOrder(CardMarketCancelRequest(orderId = orderId))
        if (!env.isSuccess) {
            throw MTeamApiException("撤销挂单失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    private fun MTeamApiEnvelope.requireObject(action: String): JsonObject {
        if (!isSuccess) {
            throw MTeamApiException("${action}失败: ${message ?: "未知错误"}", code.asStringOrNull())
        }
        return data as? JsonObject
            ?: throw MTeamApiException("${action}失败: 响应数据格式异常")
    }

    private suspend fun <T> runCardApi(action: String, block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: MTeamApiException) {
            Result.failure(e)
        } catch (e: HttpException) {
            val hint = when (e.code()) {
                401, 403 -> "鉴权失败或该账号暂未开通集卡权限 (HTTP ${e.code()})"
                404 -> "当前 API 域名暂未开放此集卡接口 (HTTP 404)"
                429 -> "请求过于频繁，请稍后再试"
                else -> "服务器错误 (HTTP ${e.code()})"
            }
            Result.failure(MTeamApiException("${action}失败: $hint", e.code().toString(), e))
        } catch (e: IOException) {
            Result.failure(MTeamApiException("${action}失败: 网络连接异常", cause = e))
        } catch (e: Exception) {
            Result.failure(MTeamApiException("${action}失败: ${e.message ?: "未知错误"}", cause = e))
        }
    }
}
