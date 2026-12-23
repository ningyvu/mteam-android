package com.ningyvu.mteam.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

// --- Request DTOs ---

@Serializable
data class CardSummaryRequest(
    val uid: Long? = null,
)

@Serializable
data class CardPackOpenRequest(
    val count: Int = 1,
)

@Serializable
data class CardInventoryRequest(
    val pageNumber: Int = 1,
    val pageSize: Int = 60,
    val keyword: String? = null,
    val filmId: String? = null,
    val rarity: String? = null,
    val provenance: String? = null,
    val title: String? = null,
    val onlyTradeable: Boolean? = null,
)

@Serializable
data class CardDecomposeRequest(
    val cardIds: List<Long>,
)

@Serializable
data class CardAlbumSearchRequest(
    val pageNumber: Int = 1,
    val pageSize: Int = 50,
)

@Serializable
data class CardAlbumRedeemRequest(
    val filmId: String,
    val cardIds: List<Long>,
)

@Serializable
data class CardMechanismUseRequest(
    val cardId: Long,
)

@Serializable
data class CardMarketSearchRequest(
    val pageNumber: Int = 1,
    val pageSize: Int = 40,
    val keyword: String? = null,
    val rarity: String? = null,
    val provenance: String? = null,
    val sort: String? = null,
)

@Serializable
data class CardOrderbookRequest(
    val filmId: String,
    val rarity: String,
    val provenance: String,
)

@Serializable
data class CardMarketBuyRequest(
    val orderId: Long? = null,
    val filmId: String? = null,
    val rarity: String? = null,
    val provenance: String? = null,
    val price: Long? = null,
)

@Serializable
data class CardMarketSellRequest(
    val cardId: Long,
    val netPrice: Long,
)

@Serializable
data class CardPageRequest(
    val pageNumber: Int = 1,
    val pageSize: Int = 50,
)

@Serializable
data class CardMarketCancelRequest(
    val orderId: Long,
)

// --- Domain Models ---

enum class CardRarity(val code: String, val colorHex: Long, val sortOrder: Int) {
    UR("UR", 0xFFEF4444, 5),
    SSR("SSR", 0xFFF59E0B, 4),
    SR("SR", 0xFFA855F7, 3),
    R("R", 0xFF3B82F6, 2),
    N("N", 0xFF64748B, 1);

    companion object {
        val ascendingOrder: List<CardRarity> = listOf(N, R, SR, SSR, UR)

        fun fromRaw(raw: String?): CardRarity {
            return when (raw?.trim()?.uppercase()) {
                "UR" -> UR
                "SSR" -> SSR
                "SR" -> SR
                "R" -> R
                else -> N
            }
        }
    }
}

data class CardConfigInfo(
    val packCost: Long = 150L,
    val decomposeValue: Map<CardRarity, Long?> = mapOf(
        CardRarity.N to 8L,
        CardRarity.R to 15L,
        CardRarity.SR to 50L,
        CardRarity.SSR to 150L,
        CardRarity.UR to null,
    ),
)

data class CardSummaryInfo(
    val rank: String = "",
    val guardingFlames: Int = 0,
    val xinwang: Int = 0,
    val totalCards: Int = 0,
    val completedAlbums: Int = 0,
)

data class PtCardItem(
    val id: String,
    val filmId: String,
    val filmName: String,
    val year: String,
    val rarity: CardRarity,
    val title: String,
    val provenance: String,
    val poster: String?,
    val serial: String?,
    val tradeLockUntil: String?,
) {
    val provenanceLabel: String
        get() = when (provenance.lowercase()) {
            "real" -> "原石"
            "forged" -> "锻造"
            "mech" -> "机制"
            else -> provenance.ifBlank { "原石" }
        }

    val numericId: Long?
        get() = id.toLongOrNull()
}

data class CardStack(
    val key: String,
    val representative: PtCardItem,
    val cards: List<PtCardItem>,
) {
    val count: Int get() = cards.size
}

data class CardInventoryPage(
    val items: List<PtCardItem>,
    val total: Int,
    val pageNumber: Int,
    val totalPages: Int,
)

data class CardDecomposeResult(
    val gained: Long,
    val balance: Long?,
)

data class CardAlbumSlot(
    val title: String,
    val provenance: String,
    val count: Int,
)

data class CardAlbumEntry(
    val filmId: String,
    val filmName: String,
    val year: String,
    val poster: String?,
    val slots: Map<CardRarity, CardAlbumSlot?>,
) {
    val collectedRarityCount: Int
        get() = CardRarity.ascendingOrder.count { slots[it] != null }

    val isComplete: Boolean
        get() = collectedRarityCount == CardRarity.ascendingOrder.size
}

data class CardAlbumPage(
    val entries: List<CardAlbumEntry>,
    val total: Int,
    val pageNumber: Int,
    val totalPages: Int,
)

data class CardAlbumRedeemResult(
    val filmId: String,
    val ashGained: Long,
    val xinwangCount: Int,
)

data class MechanismCardItem(
    val id: String,
    val type: String,
    val rarity: CardRarity,
    val serial: String?,
    val tradeLockUntil: String?,
    val usedAt: String?,
) {
    val label: String
        get() = when (type) {
            "mana_voucher" -> "魔力兑换券"
            "single_free" -> "单种免费卡"
            "vip_7d" -> "7天 VIP 卡"
            else -> type.ifBlank { "未知道具卡" }
        }

    val description: String
        get() = when (type) {
            "mana_voucher" -> "使用后立即获得魔力值奖励"
            "single_free" -> "在种子页面指定单种免费"
            "vip_7d" -> "使用后获得 7 天 VIP 会员时长"
            else -> "集卡系统特殊道具"
        }

    val isUsableDirectly: Boolean
        get() = usedAt.isNullOrBlank() && (type == "mana_voucher" || type == "vip_7d")
}

data class MechanismUseResult(
    val type: String?,
    val manaGained: Long?,
    val vipUntil: String?,
)

data class CardMarketStats(
    val vol24h: Long = 0L,
    val vol24hAmount: Long? = null,
    val activeVariants: Int = 0,
    val openOrders: Int = 0,
    val feeBurned24h: Long = 0L,
)

data class CardMarketListing(
    val filmId: String,
    val filmName: String,
    val year: String?,
    val title: String,
    val rarity: CardRarity,
    val provenance: String,
    val poster: String?,
    val lowestAsk: Long?,
    val highestBid: Long?,
    val lastPrice: Long?,
    val chg24h: Double,
    val vol24h: Long,
)

data class CardOrderbookLevel(
    val price: Long,
    val qty: Int,
    val orderId: Long? = null,
)

data class CardOrderbook(
    val asks: List<CardOrderbookLevel>,
    val bids: List<CardOrderbookLevel>,
)

data class CardMarketOrder(
    val orderId: String,
    val filmId: String,
    val filmName: String,
    val rarity: CardRarity,
    val provenance: String,
    val side: String,
    val price: Long,
    val status: String,
    val createdAt: String?,
)

// --- JSON Parsers ---

private val titleMap = mapOf(
    "ASHES_KING" to "薪王",
    "EMBER" to "殘焰",
    "SPARK" to "星火",
    "FLAME" to "薪火",
    "TORCHBEARER" to "傳火",
)

private val titlePriority = mapOf(
    "薪王" to 5,
    "殘焰" to 4,
    "星火" to 3,
    "薪火" to 2,
    "傳火" to 1,
)

fun normalizeCardTitle(raw: String?): String {
    val t = raw?.trim().orEmpty()
    if (t.isEmpty()) return "傳火"
    return titleMap[t.uppercase()] ?: t
}

fun JsonObject.parseCardConfig(): CardConfigInfo {
    val packCost = objOrNull("pack")?.get("cost")?.asLongOrZero()?.takeIf { it > 0L } ?: 150L
    val dec = objOrNull("decompose")
    val map = mapOf(
        CardRarity.N to (dec?.get("n")?.asLongOrZero()?.takeIf { it > 0L } ?: 8L),
        CardRarity.R to (dec?.get("r")?.asLongOrZero()?.takeIf { it > 0L } ?: 15L),
        CardRarity.SR to (dec?.get("sr")?.asLongOrZero()?.takeIf { it > 0L } ?: 50L),
        CardRarity.SSR to (dec?.get("ssr")?.asLongOrZero()?.takeIf { it > 0L } ?: 150L),
        CardRarity.UR to dec?.get("ur")?.asLongOrZero()?.takeIf { it > 0L },
    )
    return CardConfigInfo(packCost = packCost, decomposeValue = map)
}

fun JsonObject.parseCardSummary(): CardSummaryInfo {
    return CardSummaryInfo(
        rank = strOrEmpty("rank"),
        guardingFlames = this["guardingFlames"].asIntOrZero(),
        xinwang = this["xinwang"].asIntOrZero(),
        totalCards = this["totalCards"].asIntOrZero(),
        completedAlbums = this["completedAlbums"].asIntOrZero(),
    )
}

fun JsonObject.parsePtCardItem(): PtCardItem {
    return PtCardItem(
        id = strOrEmpty("id"),
        filmId = strOrEmpty("filmId"),
        filmName = str("filmName")?.takeIf { it.isNotBlank() }
            ?: str("name")?.takeIf { it.isNotBlank() }
            ?: strOrEmpty("filmId").ifBlank { "未知影片" },
        year = strOrEmpty("year"),
        rarity = CardRarity.fromRaw(str("rarity")),
        title = normalizeCardTitle(str("title")),
        provenance = str("provenance")?.takeIf { it.isNotBlank() } ?: "real",
        poster = str("poster")?.takeIf { it.isNotBlank() },
        serial = str("serial")?.takeIf { it.isNotBlank() },
        tradeLockUntil = str("tradeLockUntil")?.takeIf { it.isNotBlank() },
    )
}

fun List<PtCardItem>.groupIntoStacks(): List<CardStack> {
    val map = LinkedHashMap<String, MutableList<PtCardItem>>()
    for (card in this) {
        val key = "${card.filmId.ifBlank { card.filmName }}|${card.rarity.code}|${card.provenance}"
        map.getOrPut(key) { mutableListOf() }.add(card)
    }
    return map.map { (key, list) ->
        val best = list.maxByOrNull { titlePriority[it.title] ?: 0 } ?: list.first()
        CardStack(key = key, representative = best, cards = list)
    }.sortedWith(
        compareByDescending<CardStack> { it.representative.rarity.sortOrder }
            .thenByDescending { titlePriority[it.representative.title] ?: 0 }
            .thenByDescending { it.count }
    )
}

fun JsonObject.parseAlbumEntry(): CardAlbumEntry {
    val slotsObj = objOrNull("slots")
    val slots = CardRarity.ascendingOrder.associateWith { rarity ->
        val slotObj = slotsObj?.objOrNull(rarity.code)
        slotObj?.let {
            CardAlbumSlot(
                title = normalizeCardTitle(it.str("title")),
                provenance = it.str("provenance") ?: "real",
                count = it["count"].asIntOrZero().coerceAtLeast(1),
            )
        }
    }
    return CardAlbumEntry(
        filmId = strOrEmpty("filmId"),
        filmName = str("filmName")?.takeIf { it.isNotBlank() } ?: strOrEmpty("filmId"),
        year = strOrEmpty("year"),
        poster = str("poster")?.takeIf { it.isNotBlank() },
        slots = slots,
    )
}

fun JsonObject.parseMechanismCard(): MechanismCardItem {
    val type = strOrEmpty("type")
    val defaultRarity = when (type) {
        "vip_7d" -> CardRarity.SSR
        "single_free" -> CardRarity.SR
        else -> CardRarity.N
    }
    return MechanismCardItem(
        id = strOrEmpty("id"),
        type = type,
        rarity = str("rarity")?.let { CardRarity.fromRaw(it) } ?: defaultRarity,
        serial = str("serial")?.takeIf { it.isNotBlank() },
        tradeLockUntil = str("tradeLockUntil")?.takeIf { it.isNotBlank() },
        usedAt = str("usedAt")?.takeIf { it.isNotBlank() },
    )
}

fun JsonObject.parseMarketStats(): CardMarketStats {
    return CardMarketStats(
        vol24h = this["vol24h"].asLongOrZero(),
        vol24hAmount = this["vol24hAmount"]?.asLongOrZero(),
        activeVariants = this["activeVariants"].asIntOrZero(),
        openOrders = this["openOrders"].asIntOrZero(),
        feeBurned24h = this["feeBurned24h"].asLongOrZero(),
    )
}

fun JsonObject.parseMarketListing(): CardMarketListing {
    val variant = objOrNull("variant") ?: this
    return CardMarketListing(
        filmId = variant.strOrEmpty("filmId"),
        filmName = str("filmName")?.takeIf { it.isNotBlank() } ?: variant.strOrEmpty("filmId"),
        year = str("year")?.takeIf { it.isNotBlank() },
        title = str("title")?.let { normalizeCardTitle(it) } ?: "—",
        rarity = CardRarity.fromRaw(variant.str("rarity")),
        provenance = variant.str("provenance") ?: "real",
        poster = str("poster")?.takeIf { it.isNotBlank() },
        lowestAsk = this["lowestAsk"]?.asLongOrZero()?.takeIf { it > 0L },
        highestBid = this["highestBid"]?.asLongOrZero()?.takeIf { it > 0L },
        lastPrice = this["last"]?.asLongOrZero()?.takeIf { it > 0L },
        chg24h = this["chg24h"].asDoubleOrNull() ?: 0.0,
        vol24h = this["vol24h"].asLongOrZero(),
    )
}

fun JsonObject.parseOrderbook(): CardOrderbook {
    fun parseLevels(arr: JsonArray): List<CardOrderbookLevel> = arr.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val price = obj["price"].asLongOrZero()
        if (price <= 0L) return@mapNotNull null
        CardOrderbookLevel(
            price = price,
            qty = obj["qty"].asIntOrZero().coerceAtLeast(1),
            orderId = obj["orderId"]?.asLongOrZero()?.takeIf { it > 0L }
                ?: obj["id"]?.asLongOrZero()?.takeIf { it > 0L },
        )
    }
    return CardOrderbook(
        asks = parseLevels(arrayOrEmpty("asks")),
        bids = parseLevels(arrayOrEmpty("bids")),
    )
}

fun JsonObject.parseMarketOrder(): CardMarketOrder {
    val variant = objOrNull("variant") ?: this
    return CardMarketOrder(
        orderId = str("orderId")?.takeIf { it.isNotBlank() } ?: strOrEmpty("id"),
        filmId = variant.strOrEmpty("filmId"),
        filmName = str("filmName")?.takeIf { it.isNotBlank() } ?: variant.strOrEmpty("filmId"),
        rarity = CardRarity.fromRaw(variant.str("rarity")),
        provenance = variant.str("provenance") ?: "real",
        side = str("side")?.lowercase() ?: "sell",
        price = this["price"].asLongOrZero(),
        status = str("status")?.lowercase() ?: "open",
        createdAt = str("createdDate") ?: str("createdAt"),
    )
}
