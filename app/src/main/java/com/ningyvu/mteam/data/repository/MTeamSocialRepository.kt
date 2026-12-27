package com.ningyvu.mteam.data.repository

import com.ningyvu.mteam.data.model.MTeamApiException
import com.ningyvu.mteam.data.model.MessageStats
import com.ningyvu.mteam.data.model.parseStatisticCounts
import com.ningyvu.mteam.data.remote.MTeamApiService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import retrofit2.HttpException
import java.io.IOException

class MTeamSocialRepository(
    private val apiService: MTeamApiService,
) {
    suspend fun fetchMessageStats(): Result<MessageStats> = try {
        val stats = coroutineScope {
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
        Result.success(stats)
    } catch (e: HttpException) {
        Result.failure(MTeamApiException("获取未读统计失败 (HTTP ${e.code()})", e.code().toString(), e))
    } catch (e: IOException) {
        Result.failure(MTeamApiException("获取未读统计失败: 网络连接异常", cause = e))
    } catch (e: Exception) {
        Result.failure(MTeamApiException("获取未读统计失败: ${e.message ?: "未知错误"}", cause = e))
    }
}
