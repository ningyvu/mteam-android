package com.ningyvu.mteam.data.remote

import com.ningyvu.mteam.data.model.FetchCommentsRequest
import com.ningyvu.mteam.data.model.MTeamApiEnvelope
import com.ningyvu.mteam.data.model.QueryHistoryRequest
import com.ningyvu.mteam.data.model.TorrentSearchRequest
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface MTeamApiService {

    @POST("api/member/profile")
    suspend fun fetchMemberProfile(): MTeamApiEnvelope

    @POST("api/tracker/mybonus")
    suspend fun fetchMyBonus(): MTeamApiEnvelope

    @POST("api/tracker/myPeerStatistics")
    suspend fun fetchMyPeerStatistics(): MTeamApiEnvelope

    @POST("api/torrent/categoryList")
    suspend fun fetchCategoryList(): MTeamApiEnvelope

    @POST("api/torrent/search")
    suspend fun searchTorrents(@Body request: TorrentSearchRequest): MTeamApiEnvelope

    @POST("api/tracker/queryHistory")
    suspend fun queryHistory(@Body request: QueryHistoryRequest): MTeamApiEnvelope

    @Multipart
    @POST("api/torrent/detail")
    suspend fun fetchTorrentDetail(@Part("id") id: RequestBody): MTeamApiEnvelope

    @Multipart
    @POST("api/torrent/genDlToken")
    suspend fun genDlToken(@Part("id") id: RequestBody): MTeamApiEnvelope

    @Multipart
    @POST("api/torrent/collection")
    suspend fun toggleCollection(
        @Part("id") id: RequestBody,
        @Part("make") make: RequestBody,
    ): MTeamApiEnvelope

    @POST("api/comment/fetchList")
    suspend fun fetchComments(@Body request: FetchCommentsRequest): MTeamApiEnvelope
}
