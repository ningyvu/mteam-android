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
import com.ningyvu.mteam.data.model.MemberBasesRequest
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

    // --- Messages, Notifications, Friends & Member Base endpoints ---

    @POST("api/msg/statistic")
    suspend fun fetchMsgStatistic(): MTeamApiEnvelope

    @POST("api/msg/notify/statistic")
    suspend fun fetchSystemMsgStatistic(): MTeamApiEnvelope

    @POST("api/msg/boxList")
    suspend fun fetchMsgBoxList(): MTeamApiEnvelope

    @Multipart
    @POST("api/msg/search")
    suspend fun searchMessages(
        @Part("box") box: RequestBody,
        @Part("pageNumber") pageNumber: RequestBody,
        @Part("pageSize") pageSize: RequestBody,
        @Part("keyword") keyword: RequestBody? = null,
        @Part("unread") unread: RequestBody? = null,
    ): MTeamApiEnvelope

    @Multipart
    @POST("api/msg/read")
    suspend fun readMessage(@Part("msgId") msgId: RequestBody): MTeamApiEnvelope

    @Multipart
    @POST("api/msg/markRead")
    suspend fun markMessagesRead(@Part("msgIds") msgIds: RequestBody): MTeamApiEnvelope

    @Multipart
    @POST("api/msg/delete")
    suspend fun deleteMessages(@Part("msgIds") msgIds: RequestBody): MTeamApiEnvelope

    @Multipart
    @POST("api/msg/send")
    suspend fun sendMessage(
        @Part("to") to: RequestBody,
        @Part("title") title: RequestBody,
        @Part("content") content: RequestBody,
        @Part("options") options: RequestBody? = null,
    ): MTeamApiEnvelope

    @Multipart
    @POST("api/msg/reply")
    suspend fun replyMessage(
        @Part("refId") refId: RequestBody,
        @Part("to") to: RequestBody,
        @Part("title") title: RequestBody,
        @Part("content") content: RequestBody,
        @Part("options") options: RequestBody? = null,
    ): MTeamApiEnvelope

    @POST("api/friends/getFriends")
    suspend fun fetchFriends(): MTeamApiEnvelope

    @Multipart
    @POST("api/friends/addFriend")
    suspend fun addFriend(@Part("friendId") friendId: RequestBody): MTeamApiEnvelope

    @Multipart
    @POST("api/friends/removeFriend")
    suspend fun removeFriend(@Part("friendId") friendId: RequestBody): MTeamApiEnvelope

    @POST("api/friends/getBlocks")
    suspend fun fetchBlocks(): MTeamApiEnvelope

    @Multipart
    @POST("api/friends/addBlock")
    suspend fun addBlock(@Part("blockId") blockId: RequestBody): MTeamApiEnvelope

    @Multipart
    @POST("api/friends/removeBlock")
    suspend fun removeBlock(@Part("blockId") blockId: RequestBody): MTeamApiEnvelope

    @Multipart
    @POST("api/member/base")
    suspend fun fetchMemberBase(@Part("id") id: RequestBody): MTeamApiEnvelope

    @POST("api/member/bases")
    suspend fun fetchMemberBases(@Body request: MemberBasesRequest): MTeamApiEnvelope
}
