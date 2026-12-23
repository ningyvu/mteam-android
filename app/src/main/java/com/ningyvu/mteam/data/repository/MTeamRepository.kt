package com.ningyvu.mteam.data.repository

import com.ningyvu.mteam.data.model.AppConfig
import com.ningyvu.mteam.data.model.CategoryTree
import com.ningyvu.mteam.data.model.DiscountFilter
import com.ningyvu.mteam.data.model.FetchCommentsRequest
import com.ningyvu.mteam.data.model.MTeamApiEnvelope
import com.ningyvu.mteam.data.model.MTeamApiException
import com.ningyvu.mteam.data.model.MemberProfile
import com.ningyvu.mteam.data.model.QueryHistoryRequest
import com.ningyvu.mteam.data.model.TorrentCategory
import com.ningyvu.mteam.data.model.TorrentCommentList
import com.ningyvu.mteam.data.model.TorrentDetail
import com.ningyvu.mteam.data.model.TorrentItem
import com.ningyvu.mteam.data.model.TorrentSearchRequest
import com.ningyvu.mteam.data.model.TorrentSearchResult
import com.ningyvu.mteam.data.model.asDoubleOrNull
import com.ningyvu.mteam.data.model.asIntOrZero
import com.ningyvu.mteam.data.model.asLongOrZero
import com.ningyvu.mteam.data.model.asStringOrNull
import com.ningyvu.mteam.data.model.arrayOrEmpty
import com.ningyvu.mteam.data.model.objOrNull
import com.ningyvu.mteam.data.model.parseCategoryTree
import com.ningyvu.mteam.data.model.parseMemberProfile
import com.ningyvu.mteam.data.model.parseTorrentCommentList
import com.ningyvu.mteam.data.model.parseTorrentDetail
import com.ningyvu.mteam.data.model.parseTorrentItem
import com.ningyvu.mteam.data.remote.MTeamApiService
import com.ningyvu.mteam.data.remote.MTeamNetworkClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException

class MTeamRepository(
    private val apiService: MTeamApiService,
    private val networkClient: MTeamNetworkClient? = null,
) {
    suspend fun testConnection(config: AppConfig): Result<MemberProfile> {
        val tempService = networkClient?.createTemporaryService(config) ?: apiService
        return runApiCall("连接测试") {
            fetchMemberProfileInternal(tempService)
        }
    }

    suspend fun fetchMemberProfile(): Result<MemberProfile> = runApiCall("获取个人资料") {
        fetchMemberProfileInternal(apiService)
    }

    private suspend fun fetchMemberProfileInternal(service: MTeamApiService): MemberProfile = coroutineScope {
        val profileEnvelope = service.fetchMemberProfile()
        val profileObj = profileEnvelope.requireDataObject("获取个人资料")

        val bonusDeferred = async {
            runCatching {
                val resp = service.fetchMyBonus()
                if (resp.isSuccess) {
                    (resp.data as? JsonObject)
                        ?.objOrNull("formulaParams")
                        ?.get("finalBs")
                        .asDoubleOrNull()
                } else {
                    null
                }
            }.getOrNull()
        }

        val seedingDeferred = async {
            runCatching {
                val resp = service.fetchMyPeerStatistics()
                if (resp.isSuccess) {
                    (resp.data as? JsonObject)?.get("seederSize")?.asLongOrZero()
                } else {
                    null
                }
            }.getOrNull()
        }

        profileObj.parseMemberProfile(
            bonusPerHour = bonusDeferred.await(),
            seedingSizeBytes = seedingDeferred.await(),
        )
    }

    @Volatile
    private var cachedCategoryTree: CategoryTree? = null

    suspend fun fetchCategoryTree(forceRefresh: Boolean = false): Result<CategoryTree> {
        if (!forceRefresh) {
            cachedCategoryTree?.let { return Result.success(it) }
        }
        return runApiCall("获取分类列表") {
            val envelope = apiService.fetchCategoryList()
            val dataObj = envelope.requireDataObject("获取分类列表")
            dataObj.parseCategoryTree().also { cachedCategoryTree = it }
        }
    }

    suspend fun searchTorrents(
        mode: String = "normal",
        categories: List<String> = emptyList(),
        teams: List<String> = emptyList(),
        keyword: String = "",
        discountFilter: DiscountFilter = DiscountFilter.ALL,
        onlyFav: Boolean = false,
        pageNumber: Int = 1,
        pageSize: Int = 30,
    ): Result<TorrentSearchResult> = runApiCall("搜索种子") {
        val request = TorrentSearchRequest(
            mode = mode,
            visible = 1,
            pageNumber = pageNumber,
            pageSize = pageSize,
            keyword = keyword.trim().takeIf { it.isNotEmpty() },
            discount = discountFilter.apiValue,
            onlyFav = if (onlyFav) 1 else null,
            teams = teams.takeIf { it.isNotEmpty() },
            categories = categories.takeIf { it.isNotEmpty() },
        )
        val envelope = apiService.searchTorrents(request)
        val searchObj = envelope.requireDataObject("搜索种子")
        val rawItems = searchObj.arrayOrEmpty("data").mapNotNull { it as? JsonObject }

        var historyMap: Map<String, JsonObject> = emptyMap()
        var peerMap: Map<String, JsonElement> = emptyMap()

        if (rawItems.isNotEmpty()) {
            val tids = rawItems.mapNotNull { it["id"].asStringOrNull() }.filter { it.isNotBlank() }
            if (tids.isNotEmpty()) {
                runCatching {
                    val historyEnv = apiService.queryHistory(QueryHistoryRequest(tids = tids))
                    if (historyEnv.isSuccess) {
                        val historyData = historyEnv.data as? JsonObject
                        historyMap = historyData?.objOrNull("historyMap")
                            ?.mapNotNull { (k, v) -> (v as? JsonObject)?.let { k to it } }
                            ?.toMap()
                            .orEmpty()
                        peerMap = historyData?.objOrNull("peerMap").orEmpty()
                    }
                }
            }
        }

        val parsedItems = rawItems.map { it.parseTorrentItem(historyMap = historyMap, peerMap = peerMap) }
        TorrentSearchResult(
            pageNumber = searchObj["pageNumber"].asIntOrZero().coerceAtLeast(pageNumber),
            pageSize = searchObj["pageSize"].asIntOrZero().coerceAtLeast(pageSize),
            total = searchObj["total"].asIntOrZero(),
            totalPages = searchObj["totalPages"].asIntOrZero(),
            items = parsedItems,
        )
    }

    suspend fun fetchTorrentDetail(id: String, fallback: TorrentItem? = null): Result<TorrentDetail> =
        runApiCall("获取种子详情") {
            val envelope = apiService.fetchTorrentDetail(id.toPlainTextBody())
            val detailObj = envelope.requireDataObject("获取种子详情")
            detailObj.parseTorrentDetail(fallback)
        }

    suspend fun generateDownloadUrl(id: String): Result<String> = runApiCall("生成下载链接") {
        val envelope = apiService.genDlToken(id.toPlainTextBody())
        if (!envelope.isSuccess) {
            throw MTeamApiException(
                message = "生成下载链接失败: ${envelope.message ?: "未知错误"}",
                code = envelope.code.asStringOrNull(),
            )
        }
        val url = envelope.data.asStringOrNull().orEmpty()
        if (url.isBlank()) {
            throw MTeamApiException("服务器未返回有效的下载链接")
        }
        url
    }

    suspend fun toggleCollection(id: String, collect: Boolean): Result<Unit> = runApiCall("收藏操作") {
        val envelope = apiService.toggleCollection(
            id = id.toPlainTextBody(),
            make = collect.toString().toPlainTextBody(),
        )
        if (!envelope.isSuccess) {
            throw MTeamApiException(
                message = "收藏操作失败: ${envelope.message ?: "未知错误"}",
                code = envelope.code.asStringOrNull(),
            )
        }
    }

    suspend fun fetchComments(
        torrentId: String,
        pageNumber: Int = 1,
        pageSize: Int = 20,
    ): Result<TorrentCommentList> = runApiCall("获取评论") {
        val envelope = apiService.fetchComments(
            FetchCommentsRequest(
                relationId = torrentId,
                pageNumber = pageNumber,
                pageSize = pageSize,
            )
        )
        val dataObj = envelope.requireDataObject("获取评论")
        dataObj.parseTorrentCommentList()
    }

    private fun String.toPlainTextBody() = toRequestBody("text/plain".toMediaType())

    private fun MTeamApiEnvelope.requireDataObject(action: String): JsonObject {
        if (!isSuccess) {
            throw MTeamApiException(
                message = "${action}失败: ${message ?: "未知错误"}",
                code = code.asStringOrNull(),
            )
        }
        return data as? JsonObject
            ?: throw MTeamApiException("${action}失败: 响应数据格式异常")
    }

    private suspend fun <T> runApiCall(action: String, block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: MTeamApiException) {
            Result.failure(e)
        } catch (e: HttpException) {
            val hint = when (e.code()) {
                401, 403 -> "鉴权失败或被风控拦截 (HTTP ${e.code()})，请检查 API Key 和 User-Agent"
                429 -> "请求过于频繁 (HTTP 429)，请稍后再试"
                in 500..599 -> "服务器异常 (HTTP ${e.code()})"
                else -> "网络请求错误 (HTTP ${e.code()})"
            }
            Result.failure(MTeamApiException("${action}失败: $hint", e.code().toString(), e))
        } catch (e: IOException) {
            Result.failure(MTeamApiException("${action}失败: 网络连接异常，请检查网络或代理设置", cause = e))
        } catch (e: Exception) {
            Result.failure(MTeamApiException("${action}失败: ${e.message ?: "未知错误"}", cause = e))
        }
    }
}
