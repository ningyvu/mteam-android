package com.ningyvu.mteam.data.repository

import com.ningyvu.mteam.data.model.CustomMessageBox
import com.ningyvu.mteam.data.model.FriendEntry
import com.ningyvu.mteam.data.model.MTeamApiEnvelope
import com.ningyvu.mteam.data.model.MTeamApiException
import com.ningyvu.mteam.data.model.MemberBaseInfo
import com.ningyvu.mteam.data.model.MemberBasesRequest
import com.ningyvu.mteam.data.model.MessageItem
import com.ningyvu.mteam.data.model.MessagePage
import com.ningyvu.mteam.data.model.MessageStats
import com.ningyvu.mteam.data.model.arrayOrEmpty
import com.ningyvu.mteam.data.model.asIntOrZero
import com.ningyvu.mteam.data.model.asStringOrNull
import com.ningyvu.mteam.data.model.parseCustomBox
import com.ningyvu.mteam.data.model.parseFriendEntry
import com.ningyvu.mteam.data.model.parseMemberBaseInfo
import com.ningyvu.mteam.data.model.parseMemberBasesMap
import com.ningyvu.mteam.data.model.parseMessageItem
import com.ningyvu.mteam.data.model.parseStatisticCounts
import com.ningyvu.mteam.data.remote.MTeamApiService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class MTeamSocialRepository(
    private val apiService: MTeamApiService,
) {
    private val memberCache = ConcurrentHashMap<Long, MemberBaseInfo>()

    suspend fun fetchMessageStats(): Result<MessageStats> = runSocialApi("获取未读消息统计") {
        coroutineScope {
            val pmDeferred = async {
                runCatching {
                    val env = apiService.fetchMsgStatistic()
                    if (env.isSuccess) env.data.parseStatisticCounts() else 0 to 0
                }.getOrDefault(0 to 0)
            }
            val sysDeferred = async {
                runCatching {
                    val env = apiService.fetchSystemMsgStatistic()
                    if (env.isSuccess) env.data.parseStatisticCounts() else 0 to 0
                }.getOrDefault(0 to 0)
            }
            val (unreadPm, totalPm) = pmDeferred.await()
            val (unreadSys, totalSys) = sysDeferred.await()
            MessageStats(
                unreadPm = unreadPm,
                unreadSystem = unreadSys,
                totalPm = totalPm,
                totalSystem = totalSys,
            )
        }
    }

    suspend fun fetchCustomBoxes(): Result<List<CustomMessageBox>> = runSocialApi("获取自定义信箱") {
        val env = apiService.fetchMsgBoxList()
        if (!env.isSuccess) {
            throw MTeamApiException("获取自定义信箱失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
        val arr = when (val d = env.data) {
            is JsonArray -> d
            is JsonObject -> d.arrayOrEmpty("data")
            else -> JsonArray(emptyList())
        }
        arr.mapNotNull { (it as? JsonObject)?.parseCustomBox() }
    }

    suspend fun searchMessages(
        boxId: Long,
        pageNumber: Int = 1,
        pageSize: Int = 20,
        keyword: String = "",
        onlyUnread: Boolean = false,
    ): Result<MessagePage> = runSocialApi("获取消息列表") {
        val env = apiService.searchMessages(
            box = boxId.toString().toPlainPart(),
            pageNumber = pageNumber.toString().toPlainPart(),
            pageSize = pageSize.toString().toPlainPart(),
            keyword = keyword.trim().takeIf { it.isNotEmpty() }?.toPlainPart(),
            unread = if (onlyUnread) "true".toPlainPart() else null,
        )
        val obj = env.requireObject("获取消息列表")
        val rawItems = obj.arrayOrEmpty("data").mapNotNull { (it as? JsonObject)?.parseMessageItem() }
        val uids = buildSet {
            rawItems.forEach { msg ->
                msg.senderUidLong?.let(::add)
                msg.receiverUidLong?.let(::add)
            }
        }
        val memberMap = resolveMembers(uids)
        val enriched = rawItems.map { msg ->
            msg.copy(
                senderName = if (msg.isSystem) "系统通知" else msg.senderUidLong?.let { memberMap[it]?.username },
                receiverName = msg.receiverUidLong?.let { memberMap[it]?.username },
            )
        }
        val total = obj["total"].asIntOrZero().coerceAtLeast(enriched.size)
        val rawTotalPages = (obj["totalPages"] ?: obj["totalPage"]).asIntOrZero()
        val computedPages = if (pageSize > 0) ((total + pageSize - 1) / pageSize).coerceAtLeast(1) else 1
        MessagePage(
            items = enriched,
            total = total,
            pageNumber = obj["pageNumber"].asIntOrZero().coerceAtLeast(pageNumber),
            totalPages = rawTotalPages.coerceAtLeast(computedPages),
        )
    }

    suspend fun readMessage(msgId: Long): Result<MessageItem> = runSocialApi("读取消息详情") {
        val obj = apiService.readMessage(msgId.toString().toPlainPart()).requireObject("读取消息详情")
        val item = obj.parseMessageItem()
        val uids = buildSet {
            item.senderUidLong?.let(::add)
            item.receiverUidLong?.let(::add)
        }
        val memberMap = resolveMembers(uids)
        item.copy(
            senderName = if (item.isSystem) "系统通知" else item.senderUidLong?.let { memberMap[it]?.username },
            receiverName = item.receiverUidLong?.let { memberMap[it]?.username },
        )
    }

    suspend fun markMessagesRead(msgIds: List<Long>): Result<Unit> = runSocialApi("标记已读") {
        if (msgIds.isEmpty()) return@runSocialApi
        val env = apiService.markMessagesRead(msgIds.joinToString(",").toPlainPart())
        if (!env.isSuccess) {
            throw MTeamApiException("标记已读失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun deleteMessages(msgIds: List<Long>): Result<Unit> = runSocialApi("删除消息") {
        if (msgIds.isEmpty()) return@runSocialApi
        val env = apiService.deleteMessages(msgIds.joinToString(",").toPlainPart())
        if (!env.isSuccess) {
            throw MTeamApiException("删除消息失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun sendMessage(
        toUid: Long,
        title: String,
        content: String,
        saveToOutbox: Boolean = true,
    ): Result<Unit> = runSocialApi("发送私信") {
        val env = apiService.sendMessage(
            to = toUid.toString().toPlainPart(),
            title = title.trim().toPlainPart(),
            content = content.trim().toPlainPart(),
            options = if (saveToOutbox) "saveMsg".toPlainPart() else null,
        )
        if (!env.isSuccess) {
            throw MTeamApiException("发送私信失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun replyMessage(
        refId: Long,
        toUid: Long,
        title: String,
        content: String,
        saveToOutbox: Boolean = true,
    ): Result<Unit> = runSocialApi("回复私信") {
        val env = apiService.replyMessage(
            refId = refId.toString().toPlainPart(),
            to = toUid.toString().toPlainPart(),
            title = title.trim().toPlainPart(),
            content = content.trim().toPlainPart(),
            options = if (saveToOutbox) "saveMsg".toPlainPart() else null,
        )
        if (!env.isSuccess) {
            throw MTeamApiException("回复私信失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun fetchFriends(): Result<List<FriendEntry>> = runSocialApi("获取好友列表") {
        val env = apiService.fetchFriends()
        if (!env.isSuccess) {
            throw MTeamApiException("获取好友列表失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
        val arr = when (val d = env.data) {
            is JsonArray -> d
            is JsonObject -> d.arrayOrEmpty("data")
            else -> JsonArray(emptyList())
        }
        val entries = arr.mapNotNull { (it as? JsonObject)?.parseFriendEntry("friendid") }
        enrichFriends(entries)
    }

    suspend fun addFriend(friendUid: Long): Result<Unit> = runSocialApi("添加好友") {
        val env = apiService.addFriend(friendUid.toString().toPlainPart())
        if (!env.isSuccess) {
            throw MTeamApiException("添加好友失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun removeFriend(friendUid: Long): Result<Unit> = runSocialApi("删除好友") {
        val env = apiService.removeFriend(friendUid.toString().toPlainPart())
        if (!env.isSuccess) {
            throw MTeamApiException("删除好友失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun fetchBlocks(): Result<List<FriendEntry>> = runSocialApi("获取黑名单") {
        val env = apiService.fetchBlocks()
        if (!env.isSuccess) {
            throw MTeamApiException("获取黑名单失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
        val arr = when (val d = env.data) {
            is JsonArray -> d
            is JsonObject -> d.arrayOrEmpty("data")
            else -> JsonArray(emptyList())
        }
        val entries = arr.mapNotNull { (it as? JsonObject)?.parseFriendEntry("blockid") }
        enrichFriends(entries)
    }

    suspend fun addBlock(blockUid: Long): Result<Unit> = runSocialApi("加入黑名单") {
        val env = apiService.addBlock(blockUid.toString().toPlainPart())
        if (!env.isSuccess) {
            throw MTeamApiException("加入黑名单失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun removeBlock(blockUid: Long): Result<Unit> = runSocialApi("移出黑名单") {
        val env = apiService.removeBlock(blockUid.toString().toPlainPart())
        if (!env.isSuccess) {
            throw MTeamApiException("移出黑名单失败: ${env.message ?: "未知错误"}", env.code.asStringOrNull())
        }
    }

    suspend fun lookupMember(uid: Long): Result<MemberBaseInfo> = runSocialApi("查询用户信息") {
        memberCache[uid]?.let { return@runSocialApi it }
        val obj = apiService.fetchMemberBase(uid.toString().toPlainPart()).requireObject("查询用户信息")
        val info = obj.parseMemberBaseInfo(fallbackId = uid)
            ?: throw MTeamApiException("未找到 UID 为 $uid 的用户")
        memberCache[info.id] = info
        info
    }

    private suspend fun enrichFriends(entries: List<FriendEntry>): List<FriendEntry> {
        if (entries.isEmpty()) return emptyList()
        val memberMap = resolveMembers(entries.map { it.memberId }.toSet())
        return entries.map { entry ->
            val info = memberMap[entry.memberId]
            if (info != null) {
                entry.copy(
                    username = info.username,
                    avatarUrl = info.avatarUrl,
                    lastBrowse = info.lastBrowse,
                    title = info.title,
                )
            } else {
                entry
            }
        }
    }

    private suspend fun resolveMembers(uids: Set<Long>): Map<Long, MemberBaseInfo> {
        val validIds = uids.filter { it > 0L }
        if (validIds.isEmpty()) return emptyMap()
        val missing = validIds.filter { !memberCache.containsKey(it) }
        if (missing.isNotEmpty()) {
            // OpenAPI UserBaseBatchQuery maxItems = 100
            missing.chunked(100).forEach { batch ->
                runCatching {
                    val env = apiService.fetchMemberBases(MemberBasesRequest(ids = batch))
                    if (env.isSuccess) {
                        val parsed = env.data.parseMemberBasesMap()
                        memberCache.putAll(parsed)
                    }
                }
            }
        }
        return validIds.mapNotNull { id -> memberCache[id]?.let { id to it } }.toMap()
    }

    private fun String.toPlainPart(): RequestBody =
        this.toRequestBody("text/plain".toMediaType())

    private fun MTeamApiEnvelope.requireObject(action: String): JsonObject {
        if (!isSuccess) {
            throw MTeamApiException("${action}失败: ${message ?: "未知错误"}", code.asStringOrNull())
        }
        return data as? JsonObject
            ?: throw MTeamApiException("${action}失败: 响应数据格式异常")
    }

    private suspend fun <T> runSocialApi(action: String, block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: MTeamApiException) {
            Result.failure(e)
        } catch (e: HttpException) {
            val hint = when (e.code()) {
                401, 403 -> "鉴权失败或该 API Key 缺少对应权限 (HTTP ${e.code()})"
                404 -> "当前 API 域名未开放此接口 (HTTP 404)"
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
