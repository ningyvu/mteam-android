package com.ningyvu.mteam.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Serializable
data class MTeamApiEnvelope(
    val code: JsonElement? = null,
    val message: String? = null,
    val data: JsonElement? = null,
) {
    val isSuccess: Boolean
        get() = code?.asStringOrNull() == "0"
}

@Serializable
data class TorrentSearchRequest(
    val mode: String = "normal",
    val visible: Int = 1,
    val pageNumber: Int = 1,
    val pageSize: Int = 30,
    val keyword: String? = null,
    val discount: String? = null,
    val onlyFav: Int? = null,
    val teams: List<String>? = null,
)

@Serializable
data class QueryHistoryRequest(
    val tids: List<String>,
)

@Serializable
data class FetchCommentsRequest(
    val type: String = "TORRENT",
    val relationId: String,
    val pageNumber: Int = 1,
    val pageSize: Int = 20,
)

class MTeamApiException(
    message: String,
    val code: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

fun JsonElement?.asStringOrNull(): String? {
    if (this == null || this is JsonNull) return null
    return (this as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }
}

fun JsonElement?.asLongOrZero(): Long {
    if (this == null || this is JsonNull) return 0L
    val primitive = this as? JsonPrimitive ?: return 0L
    return primitive.longOrNull
        ?: primitive.doubleOrNull?.toLong()
        ?: primitive.contentOrNull?.trim()?.toLongOrNull()
        ?: 0L
}

fun JsonElement?.asIntOrZero(): Int = asLongOrZero().toInt()

fun JsonElement?.asDoubleOrNull(): Double? {
    if (this == null || this is JsonNull) return null
    val primitive = this as? JsonPrimitive ?: return null
    return primitive.doubleOrNull ?: primitive.contentOrNull?.trim()?.toDoubleOrNull()
}

fun JsonElement?.asBoolOrFalse(): Boolean {
    if (this == null || this is JsonNull) return false
    val primitive = this as? JsonPrimitive ?: return false
    return primitive.booleanOrNull
        ?: primitive.contentOrNull?.trim()?.lowercase()?.let { it == "true" || it == "1" }
        ?: false
}

fun JsonObject.objOrNull(key: String): JsonObject? {
    val element = this[key] ?: return null
    return element as? JsonObject
}

fun JsonObject.arrayOrEmpty(key: String): JsonArray {
    val element = this[key] ?: return JsonArray(emptyList())
    return element as? JsonArray ?: JsonArray(emptyList())
}

fun JsonObject.str(key: String): String? = this[key].asStringOrNull()

fun JsonObject.strOrEmpty(key: String): String = str(key).orEmpty()

fun JsonObject.parseMemberProfile(
    bonusPerHour: Double?,
    seedingSizeBytes: Long?,
): MemberProfile {
    val mc = objOrNull("memberCount")
    val status = objOrNull("memberStatus")
    return MemberProfile(
        username = strOrEmpty("username"),
        uploadedBytes = mc?.get("uploaded").asLongOrZero(),
        downloadedBytes = mc?.get("downloaded").asLongOrZero(),
        shareRate = mc?.get("shareRate").asDoubleOrNull() ?: 0.0,
        bonus = mc?.get("bonus").asDoubleOrNull() ?: 0.0,
        bonusPerHour = bonusPerHour,
        seedingSizeBytes = seedingSizeBytes,
        lastBrowse = status?.str("lastBrowse"),
    )
}

fun JsonObject.parseTorrentItem(
    historyMap: Map<String, JsonObject> = emptyMap(),
    peerMap: Map<String, JsonElement> = emptyMap(),
): TorrentItem {
    val id = strOrEmpty("id")
    val name = strOrEmpty("name")
    val smallDescr = strOrEmpty("smallDescr")
    val status = objOrNull("status") ?: JsonObject(emptyMap())
    val promotionRule = status.objOrNull("promotionRule") ?: JsonObject(emptyMap())

    val imageList = arrayOrEmpty("imageList")
        .mapNotNull { it.asStringOrNull()?.trim() }
        .filter { it.isNotEmpty() }

    val labelsNew = arrayOrEmpty("labelsNew")
        .mapNotNull { it.asStringOrNull()?.trim() }
        .filter { it.isNotEmpty() }

    var rawDiscount = promotionRule.str("discount") ?: status.str("discount")
    var discountEndTime = promotionRule.str("endTime") ?: status.str("discountEndTime")
    val toppingLevel = status["toppingLevel"].asIntOrZero()
    val toppingEndTime = status.str("toppingEndTime")
    if (toppingLevel == 1) {
        rawDiscount = "FREE"
        if (!toppingEndTime.isNullOrBlank()) {
            discountEndTime = toppingEndTime
        }
    }

    val history = historyMap[id]
    val downloadStatus = when {
        history != null && history["timesCompleted"].asIntOrZero() > 0 -> DownloadStatus.COMPLETED
        peerMap.containsKey(id) -> DownloadStatus.DOWNLOADING
        else -> DownloadStatus.NONE
    }

    val douban = str("doubanRating")?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" && it.uppercase() != "N/A" }
    val imdb = str("imdbRating")?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" && it.uppercase() != "N/A" }

    return TorrentItem(
        id = id,
        name = name,
        smallDescr = smallDescr,
        sizeBytes = this["size"].asLongOrZero(),
        seeders = status["seeders"].asIntOrZero(),
        leechers = status["leechers"].asIntOrZero(),
        comments = status["comments"].asIntOrZero(),
        discount = DiscountType.fromRaw(rawDiscount),
        discountEndTime = discountEndTime?.takeIf { it.isNotBlank() },
        isTop = toppingLevel > 0,
        imageList = imageList,
        tags = TorrentTag.extract(name, labelsNew),
        rawLabels = labelsNew,
        downloadStatus = downloadStatus,
        isCollected = this["collection"].asBoolOrFalse(),
        createdDate = str("createdDate"),
        doubanRating = douban,
        imdbRating = imdb,
    )
}

fun JsonObject.parseTorrentDetail(fallback: TorrentItem? = null): TorrentDetail {
    val item = parseTorrentItem()
    return TorrentDetail(
        id = item.id.ifBlank { fallback?.id.orEmpty() },
        name = item.name.ifBlank { fallback?.name.orEmpty() },
        smallDescr = item.smallDescr.ifBlank { fallback?.smallDescr.orEmpty() },
        descr = strOrEmpty("descr"),
        sizeBytes = if (item.sizeBytes > 0L) item.sizeBytes else (fallback?.sizeBytes ?: 0L),
        seeders = if (item.seeders > 0 || objOrNull("status") != null) item.seeders else (fallback?.seeders ?: 0),
        leechers = if (item.leechers > 0 || objOrNull("status") != null) item.leechers else (fallback?.leechers ?: 0),
        comments = if (item.comments > 0 || objOrNull("status") != null) item.comments else (fallback?.comments ?: 0),
        discount = if (item.discount != DiscountType.NORMAL) item.discount else (fallback?.discount ?: DiscountType.NORMAL),
        discountEndTime = item.discountEndTime ?: fallback?.discountEndTime,
        isTop = item.isTop || (fallback?.isTop == true),
        imageList = item.imageList.ifEmpty { fallback?.imageList.orEmpty() },
        tags = item.tags.ifEmpty { fallback?.tags.orEmpty() },
        isCollected = if (containsKey("collection")) item.isCollected else (fallback?.isCollected == true),
        createdDate = item.createdDate ?: fallback?.createdDate,
        doubanRating = item.doubanRating ?: fallback?.doubanRating,
        imdbRating = item.imdbRating ?: fallback?.imdbRating,
        doubanUrl = str("douban"),
        imdbUrl = str("imdb"),
    )
}

fun JsonObject.parseTorrentCommentList(): TorrentCommentList {
    val rawList = arrayOrEmpty("data")
    val comments = rawList.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        TorrentComment(
            id = obj.strOrEmpty("id"),
            author = obj.str("author").orEmpty().ifBlank { "匿名用户" },
            text = obj.strOrEmpty("text"),
            createdDate = obj.str("createdDate"),
            lastModifiedDate = obj.str("lastModifiedDate"),
            editedBy = obj.str("editedBy")?.takeIf { it.isNotBlank() },
        )
    }
    return TorrentCommentList(
        pageNumber = this["pageNumber"].asIntOrZero().coerceAtLeast(1),
        pageSize = this["pageSize"].asIntOrZero().coerceAtLeast(20),
        total = this["total"].asIntOrZero(),
        totalPages = this["totalPages"].asIntOrZero(),
        comments = comments,
    )
}
