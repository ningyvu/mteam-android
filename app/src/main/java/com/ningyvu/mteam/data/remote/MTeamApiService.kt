package com.ningyvu.mteam.data.remote

import com.ningyvu.mteam.data.model.CardAlbumRedeemRequest
import com.ningyvu.mteam.data.model.CardAlbumSearchRequest
import com.ningyvu.mteam.data.model.CardDecomposeRequest
import com.ningyvu.mteam.data.model.CardInventoryRequest
import com.ningyvu.mteam.data.model.CardMarketBuyRequest
import com.ningyvu.mteam.data.model.CardMarketCancelRequest
import com.ningyvu.mteam.data.model.CardMarketSearchRequest
import com.ningyvu.mteam.data.model.CardMarketSellRequest
import com.ningyvu.mteam.data.model.CardMechanismUseRequest
import com.ningyvu.mteam.data.model.CardOrderbookRequest
import com.ningyvu.mteam.data.model.CardPackOpenRequest
import com.ningyvu.mteam.data.model.CardPageRequest
import com.ningyvu.mteam.data.model.CardSummaryRequest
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

    // --- PT-Card (集卡) endpoints ---

    @POST("api/pt-card/config")
    suspend fun fetchCardConfig(@Body body: Map<String, String> = emptyMap()): MTeamApiEnvelope

    @POST("api/pt-card/gem/balance")
    suspend fun fetchCardGemBalance(@Body body: Map<String, String> = emptyMap()): MTeamApiEnvelope

    @POST("api/pt-card/summary")
    suspend fun fetchCardSummary(@Body request: CardSummaryRequest = CardSummaryRequest()): MTeamApiEnvelope

    @POST("api/pt-card/pack/open")
    suspend fun openCardPack(@Body request: CardPackOpenRequest): MTeamApiEnvelope

    @POST("api/pt-card/inventory")
    suspend fun fetchCardInventory(@Body request: CardInventoryRequest): MTeamApiEnvelope

    @POST("api/pt-card/decompose")
    suspend fun decomposeCards(@Body request: CardDecomposeRequest): MTeamApiEnvelope

    @POST("api/pt-card/album")
    suspend fun fetchCardAlbum(@Body request: CardAlbumSearchRequest): MTeamApiEnvelope

    @POST("api/pt-card/album/redeem")
    suspend fun redeemCardAlbum(@Body request: CardAlbumRedeemRequest): MTeamApiEnvelope

    @POST("api/pt-card/mechanism/list")
    suspend fun fetchCardMechanisms(@Body body: Map<String, String> = emptyMap()): MTeamApiEnvelope

    @POST("api/pt-card/mechanism/use")
    suspend fun useCardMechanism(@Body request: CardMechanismUseRequest): MTeamApiEnvelope

    @POST("api/pt-card/market/stats")
    suspend fun fetchCardMarketStats(@Body body: Map<String, String> = emptyMap()): MTeamApiEnvelope

    @POST("api/pt-card/market/list")
    suspend fun fetchCardMarketList(@Body request: CardMarketSearchRequest): MTeamApiEnvelope

    @POST("api/pt-card/market/orderbook")
    suspend fun fetchCardOrderbook(@Body request: CardOrderbookRequest): MTeamApiEnvelope

    @POST("api/pt-card/market/buy")
    suspend fun buyMarketCard(@Body request: CardMarketBuyRequest): MTeamApiEnvelope

    @POST("api/pt-card/market/sell")
    suspend fun sellMarketCard(@Body request: CardMarketSellRequest): MTeamApiEnvelope

    @POST("api/pt-card/market/myorders")
    suspend fun fetchMyMarketOrders(@Body request: CardPageRequest): MTeamApiEnvelope

    @POST("api/pt-card/market/cancel")
    suspend fun cancelMarketOrder(@Body request: CardMarketCancelRequest): MTeamApiEnvelope

    // --- Unread message & notification statistics (supported by x-api-key) ---

    @POST("api/msg/statistic")
    suspend fun fetchMsgStatistic(): MTeamApiEnvelope

    @POST("api/msg/notify/statistic")
    suspend fun fetchSystemMsgStatistic(): MTeamApiEnvelope
}
