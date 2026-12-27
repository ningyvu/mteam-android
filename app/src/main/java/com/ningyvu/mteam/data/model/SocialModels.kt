package com.ningyvu.mteam.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class MemberBasesRequest(
    val ids: List<Long>,
)

enum class MessageBoxType(val boxId: Long, val label: String) {
    INBOX(1L, "收件箱"),
    SYSTEM(-2L, "系统通知"),
    OUTBOX(-1L, "发件箱"),
}

data class CustomMessageBox(
    val id: Long,
    val name: String,
)

data class MessageStats(
    val unreadPm: Int = 0,
    val unreadSystem: Int = 0,
    val totalPm: Int = 0,
    val totalSystem: Int = 0,
) {
    val totalUnread: Int
        get() = unreadPm + unreadSystem
}

data class MessageItem(
    val id: Long,
    val title: String,
    val senderId: String,
    val receiverId: String,
    val unread: Boolean,
    val createdDate: String,
    val location: Long = 1L,
    val answered: Boolean = false,
    val answeredBy: String? = null,
    val context: String = "",
    val senderName: String? = null,
    val receiverName: String? = null,
) {
    val isSystem: Boolean
        get() = senderId == "0" || senderId.isBlank()

    val senderUidLong: Long?
        get() = senderId.toLongOrNull()?.takeIf { it > 0L }

    val receiverUidLong: Long?
        get() = receiverId.toLongOrNull()?.takeIf { it > 0L }

    val displayTitle: String
        get() = title.ifBlank { "(无主题)" }
}

data class MessagePage(
    val items: List<MessageItem>,
    val total: Int,
    val pageNumber: Int,
    val totalPages: Int,
)

data class MemberBaseInfo(
    val id: Long,
    val username: String,
    val avatarUrl: String? = null,
    val lastBrowse: String? = null,
    val title: String? = null,
    val role: String? = null,
)

data class FriendEntry(
    val recordId: String,
    val memberId: Long,
    val username: String? = null,
    val avatarUrl: String? = null,
    val lastBrowse: String? = null,
    val title: String? = null,
) {
    val displayName: String
        get() = username?.takeIf { it.isNotBlank() } ?: "UID $memberId"
}

/**
 * Parses `/api/msg/statistic` or `/api/msg/notify/statistic` data into (unreadCount, totalCount).
 * M-Team web reads `data.unMake` for unread count.
 */
fun JsonElement?.parseStatisticCounts(): Pair<Int, Int> {
    if (this == null) return 0 to 0
    return when (this) {
        is JsonObject -> {
            val unread = (this["unMake"] ?: this["unread"] ?: this["unreads"]).asIntOrZero()
            val total = (this["count"] ?: this["total"] ?: this["make"]).asIntOrZero()
            unread.coerceAtLeast(0) to total.coerceAtLeast(unread)
        }
        else -> {
            val n = this.asIntOrZero().coerceAtLeast(0)
            n to n
        }
    }
}

fun JsonObject.parseMessageItem(): MessageItem {
    return MessageItem(
        id = this["id"].asLongOrZero(),
        title = strOrEmpty("title"),
        senderId = str("sender") ?: "0",
        receiverId = str("receiver") ?: "",
        unread = this["unread"].asBoolOrFalse(),
        createdDate = str("createdDate") ?: str("added") ?: "",
        location = this["location"]?.asLongOrZero() ?: 1L,
        answered = this["answered"].asBoolOrFalse(),
        answeredBy = str("answeredby"),
        context = str("context") ?: str("content") ?: "",
    )
}

fun JsonObject.parseCustomBox(): CustomMessageBox? {
    val id = this["id"].asLongOrZero()
    val name = str("name")?.trim().orEmpty()
    if (id <= 0L || name.isBlank()) return null
    return CustomMessageBox(id = id, name = name)
}

fun JsonObject.parseFriendEntry(primaryMemberKey: String): FriendEntry? {
    val memberId = (this[primaryMemberKey]
        ?: this["friendid"]
        ?: this["friendId"]
        ?: this["blockid"]
        ?: this["blockId"]
        ?: this["uid"]).asLongOrZero()
    if (memberId <= 0L) return null
    val recordId = str("id") ?: memberId.toString()
    return FriendEntry(
        recordId = recordId,
        memberId = memberId,
    )
}

fun JsonObject.parseMemberBaseInfo(fallbackId: Long = 0L): MemberBaseInfo? {
    val id = this["id"].asLongOrZero().takeIf { it > 0L } ?: fallbackId
    if (id <= 0L) return null
    val username = str("username")?.trim().orEmpty()
    val statusObj = objOrNull("memberStatus")
    val avatar = str("avatarUrl")
        ?: str("avatar")
        ?: statusObj?.str("avatarUrl")
    val lastBrowse = str("lastBrowse")
        ?: statusObj?.str("lastBrowse")
    val title = str("title")
        ?: statusObj?.str("title")
    val role = str("role")
    return MemberBaseInfo(
        id = id,
        username = username.ifBlank { "UID $id" },
        avatarUrl = avatar?.takeIf { it.isNotBlank() },
        lastBrowse = lastBrowse?.takeIf { it.isNotBlank() },
        title = title?.takeIf { it.isNotBlank() },
        role = role?.takeIf { it.isNotBlank() },
    )
}

fun JsonElement?.parseMemberBasesMap(): Map<Long, MemberBaseInfo> {
    if (this == null) return emptyMap()
    val result = LinkedHashMap<Long, MemberBaseInfo>()
    when (this) {
        is JsonObject -> {
            for ((key, value) in this) {
                val obj = value as? JsonObject ?: continue
                val keyId = key.toLongOrNull() ?: 0L
                val info = obj.parseMemberBaseInfo(fallbackId = keyId) ?: continue
                result[info.id] = info
            }
        }
        is JsonArray -> {
            for (el in this) {
                val obj = el as? JsonObject ?: continue
                val info = obj.parseMemberBaseInfo() ?: continue
                result[info.id] = info
            }
        }
        else -> Unit
    }
    return result
}
