package com.ningyvu.mteam.data.model

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

data class MessageStats(
    val unreadPm: Int = 0,
    val unreadSystem: Int = 0,
    val totalPm: Int = 0,
    val totalSystem: Int = 0,
) {
    val totalUnread: Int
        get() = unreadPm + unreadSystem
}

/**
 * Parses `/api/msg/statistic` or `/api/msg/notify/statistic` data into (unreadCount, totalCount).
 * M-Team backend returns `unMake` for unread items and `count` for total items.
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
