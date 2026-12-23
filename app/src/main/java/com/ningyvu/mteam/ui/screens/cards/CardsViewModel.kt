package com.ningyvu.mteam.ui.screens.cards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ningyvu.mteam.data.model.CardAlbumEntry
import com.ningyvu.mteam.data.model.CardConfigInfo
import com.ningyvu.mteam.data.model.CardMarketListing
import com.ningyvu.mteam.data.model.CardMarketOrder
import com.ningyvu.mteam.data.model.CardMarketStats
import com.ningyvu.mteam.data.model.CardOrderbook
import com.ningyvu.mteam.data.model.CardRarity
import com.ningyvu.mteam.data.model.CardStack
import com.ningyvu.mteam.data.model.CardSummaryInfo
import com.ningyvu.mteam.data.model.MechanismCardItem
import com.ningyvu.mteam.data.model.PtCardItem
import com.ningyvu.mteam.data.model.groupIntoStacks
import com.ningyvu.mteam.data.repository.MTeamCardRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CardsSubTab(val label: String) {
    FORGE("工坊"),
    INVENTORY("背包"),
    ALBUM("卡册"),
    MARKET("市场"),
}

data class CardsUiState(
    val activeTab: CardsSubTab = CardsSubTab.FORGE,
    val gemBalance: Long? = null,
    val config: CardConfigInfo = CardConfigInfo(),
    val summary: CardSummaryInfo = CardSummaryInfo(),
    val isRefreshingHeader: Boolean = false,
    // Forge
    val isOpeningPack: Boolean = false,
    val lastDrawnCards: List<PtCardItem>? = null,
    val mechanisms: List<MechanismCardItem> = emptyList(),
    val isLoadingMechanisms: Boolean = false,
    // Inventory
    val inventoryCards: List<PtCardItem> = emptyList(),
    val inventoryStacks: List<CardStack> = emptyList(),
    val inventoryTotal: Int = 0,
    val inventoryRarityFilter: CardRarity? = null,
    val inventoryKeyword: String = "",
    val isLoadingInventory: Boolean = false,
    val inventoryError: String? = null,
    val isBusyAction: Boolean = false,
    // Album
    val albumEntries: List<CardAlbumEntry> = emptyList(),
    val albumTotal: Int = 0,
    val isLoadingAlbum: Boolean = false,
    val albumError: String? = null,
    // Market
    val showMyOrders: Boolean = false,
    val marketStats: CardMarketStats = CardMarketStats(),
    val marketListings: List<CardMarketListing> = emptyList(),
    val marketKeyword: String = "",
    val marketRarityFilter: CardRarity? = null,
    val isLoadingMarket: Boolean = false,
    val marketError: String? = null,
    val myOrders: List<CardMarketOrder> = emptyList(),
    val isLoadingMyOrders: Boolean = false,
    val selectedMarketListing: CardMarketListing? = null,
    val selectedOrderbook: CardOrderbook? = null,
    val isLoadingOrderbook: Boolean = false,
    // Feedback
    val snackbarMessage: String? = null,
)

class CardsViewModel(
    private val repository: MTeamCardRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CardsUiState())
    val uiState: StateFlow<CardsUiState> = _uiState.asStateFlow()

    init {
        refreshAll()
    }

    fun selectTab(tab: CardsSubTab) {
        _uiState.update { it.copy(activeTab = tab) }
        when (tab) {
            CardsSubTab.FORGE -> if (_uiState.value.mechanisms.isEmpty()) loadMechanisms()
            CardsSubTab.INVENTORY -> if (_uiState.value.inventoryCards.isEmpty()) loadInventory()
            CardsSubTab.ALBUM -> if (_uiState.value.albumEntries.isEmpty()) loadAlbum()
            CardsSubTab.MARKET -> if (_uiState.value.marketListings.isEmpty()) loadMarket()
        }
    }

    fun refreshAll() {
        loadHeader()
        when (_uiState.value.activeTab) {
            CardsSubTab.FORGE -> loadMechanisms()
            CardsSubTab.INVENTORY -> loadInventory()
            CardsSubTab.ALBUM -> loadAlbum()
            CardsSubTab.MARKET -> {
                if (_uiState.value.showMyOrders) loadMyOrders() else loadMarket()
            }
        }
    }

    private fun loadHeader() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingHeader = true) }
            val cfgDeferred = async { repository.fetchConfig() }
            val balDeferred = async { repository.fetchGemBalance() }
            val sumDeferred = async { repository.fetchSummary() }

            val cfg = cfgDeferred.await().getOrNull()
            val bal = balDeferred.await().getOrNull()
            val sum = sumDeferred.await().getOrNull()

            _uiState.update { current ->
                current.copy(
                    config = cfg ?: current.config,
                    gemBalance = bal ?: current.gemBalance,
                    summary = sum ?: current.summary,
                    isRefreshingHeader = false,
                )
            }
        }
    }

    fun openPack(count: Int) {
        if (_uiState.value.isOpeningPack) return
        viewModelScope.launch {
            _uiState.update { it.copy(isOpeningPack = true) }
            val result = repository.openPack(count)
            result.onSuccess { cards ->
                _uiState.update {
                    it.copy(
                        isOpeningPack = false,
                        lastDrawnCards = cards.sortedByDescending { c -> c.rarity.sortOrder },
                    )
                }
                loadHeader()
                loadInventory()
                loadMechanisms()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isOpeningPack = false,
                        snackbarMessage = err.message ?: "开卡包失败",
                    )
                }
            }
        }
    }

    fun dismissPackResult() {
        _uiState.update { it.copy(lastDrawnCards = null) }
    }

    fun loadMechanisms() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMechanisms = true) }
            repository.fetchMechanisms().onSuccess { list ->
                _uiState.update { it.copy(mechanisms = list, isLoadingMechanisms = false) }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMechanisms = false) }
            }
        }
    }

    fun useMechanism(item: MechanismCardItem) {
        val id = item.id.toLongOrNull() ?: return
        if (_uiState.value.isBusyAction) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyAction = true) }
            repository.useMechanism(id).onSuccess { res ->
                val detail = buildString {
                    append("已使用「${item.label}」")
                    res.manaGained?.let { append("，获得 $it 魔力") }
                    res.vipUntil?.takeIf { it.isNotBlank() }?.let { append("，VIP 有效期至 $it") }
                }
                _uiState.update { it.copy(isBusyAction = false, snackbarMessage = detail) }
                loadMechanisms()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusyAction = false, snackbarMessage = err.message ?: "使用道具失败")
                }
            }
        }
    }

    fun onInventoryKeywordChange(kw: String) {
        _uiState.update { it.copy(inventoryKeyword = kw) }
    }

    fun selectInventoryRarity(rarity: CardRarity?) {
        _uiState.update { it.copy(inventoryRarityFilter = rarity) }
        loadInventory()
    }

    fun loadInventory() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingInventory = true, inventoryError = null) }
            repository.fetchInventory(
                pageNumber = 1,
                pageSize = 200,
                keyword = state.inventoryKeyword,
                rarity = state.inventoryRarityFilter,
            ).onSuccess { page ->
                _uiState.update {
                    it.copy(
                        inventoryCards = page.items,
                        inventoryStacks = page.items.groupIntoStacks(),
                        inventoryTotal = page.total,
                        isLoadingInventory = false,
                        inventoryError = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingInventory = false,
                        inventoryError = err.message ?: "加载背包失败",
                    )
                }
            }
        }
    }

    fun decomposeSingleCard(card: PtCardItem) {
        val id = card.numericId ?: return
        decomposeIds(listOf(id))
    }

    fun decomposeDuplicateLowRarity() {
        // Keep 1 representative copy in every N/R stack, decompose only extra duplicates
        val dupIds = _uiState.value.inventoryStacks
            .filter { it.representative.rarity == CardRarity.N || it.representative.rarity == CardRarity.R }
            .flatMap { stack ->
                stack.cards
                    .filter { it.id != stack.representative.id }
                    .mapNotNull { it.numericId }
            }
        if (dupIds.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "当前没有多余的重复 N / R 卡片可分解") }
            return
        }
        decomposeIds(dupIds)
    }

    private fun decomposeIds(ids: List<Long>) {
        if (_uiState.value.isBusyAction) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyAction = true) }
            repository.decomposeCards(ids).onSuccess { res ->
                _uiState.update { current ->
                    current.copy(
                        isBusyAction = false,
                        gemBalance = res.balance ?: current.gemBalance,
                        snackbarMessage = "分解 ${ids.size} 张卡片，获得 ${res.gained} 灰烬",
                    )
                }
                loadHeader()
                loadInventory()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusyAction = false, snackbarMessage = err.message ?: "分解失败")
                }
            }
        }
    }

    fun sellCard(card: PtCardItem, netPrice: Long) {
        val id = card.numericId ?: return
        if (netPrice <= 0L) {
            _uiState.update { it.copy(snackbarMessage = "请输入大于 0 的上架价格") }
            return
        }
        if (_uiState.value.isBusyAction) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyAction = true) }
            repository.sellCard(cardId = id, netPrice = netPrice).onSuccess {
                _uiState.update {
                    it.copy(
                        isBusyAction = false,
                        snackbarMessage = "已挂单出售「${card.filmName}」(${card.rarity.code})，净价 $netPrice",
                    )
                }
                loadInventory()
                loadMyOrders()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusyAction = false, snackbarMessage = err.message ?: "上架出售失败")
                }
            }
        }
    }

    fun loadAlbum() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAlbum = true, albumError = null) }
            repository.fetchAlbum(pageNumber = 1, pageSize = 100).onSuccess { page ->
                _uiState.update {
                    it.copy(
                        albumEntries = page.entries,
                        albumTotal = page.total,
                        isLoadingAlbum = false,
                        albumError = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoadingAlbum = false, albumError = err.message ?: "加载卡册失败")
                }
            }
        }
    }

    fun redeemAlbum(entry: CardAlbumEntry) {
        if (_uiState.value.isBusyAction) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyAction = true) }
            repository.redeemAlbum(entry.filmId).onSuccess { res ->
                _uiState.update {
                    it.copy(
                        isBusyAction = false,
                        snackbarMessage = "图鉴「${entry.filmName}」领奖成功！获得 ${res.ashGained} 灰烬",
                    )
                }
                loadHeader()
                loadAlbum()
                loadInventory()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusyAction = false, snackbarMessage = err.message ?: "领取奖励失败")
                }
            }
        }
    }

    fun toggleMarketOrdersView(showMyOrders: Boolean) {
        _uiState.update { it.copy(showMyOrders = showMyOrders) }
        if (showMyOrders) loadMyOrders() else loadMarket()
    }

    fun onMarketKeywordChange(kw: String) {
        _uiState.update { it.copy(marketKeyword = kw) }
    }

    fun selectMarketRarity(rarity: CardRarity?) {
        _uiState.update { it.copy(marketRarityFilter = rarity) }
        loadMarket()
    }

    fun loadMarket() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMarket = true, marketError = null) }
            val statsDeferred = async { repository.fetchMarketStats() }
            val listDeferred = async {
                repository.fetchMarketList(
                    pageNumber = 1,
                    pageSize = 50,
                    keyword = state.marketKeyword,
                    rarity = state.marketRarityFilter,
                )
            }
            val stats = statsDeferred.await().getOrNull()
            val listRes = listDeferred.await()

            listRes.onSuccess { items ->
                _uiState.update {
                    it.copy(
                        marketStats = stats ?: it.marketStats,
                        marketListings = items,
                        isLoadingMarket = false,
                        marketError = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        marketStats = stats ?: it.marketStats,
                        isLoadingMarket = false,
                        marketError = err.message ?: "加载市场失败",
                    )
                }
            }
        }
    }

    fun openOrderbook(listing: CardMarketListing) {
        _uiState.update {
            it.copy(
                selectedMarketListing = listing,
                selectedOrderbook = null,
                isLoadingOrderbook = true,
            )
        }
        viewModelScope.launch {
            repository.fetchOrderbook(
                filmId = listing.filmId,
                rarity = listing.rarity,
                provenance = listing.provenance,
            ).onSuccess { ob ->
                _uiState.update { it.copy(selectedOrderbook = ob, isLoadingOrderbook = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoadingOrderbook = false, snackbarMessage = err.message ?: "获取盘口失败")
                }
            }
        }
    }

    fun closeOrderbook() {
        _uiState.update { it.copy(selectedMarketListing = null, selectedOrderbook = null) }
    }

    fun buyFromMarket(listing: CardMarketListing, price: Long, orderId: Long? = null) {
        if (_uiState.value.isBusyAction) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyAction = true) }
            repository.buyMarketOrder(
                orderId = orderId,
                filmId = if (orderId == null) listing.filmId else null,
                rarity = if (orderId == null) listing.rarity else null,
                provenance = if (orderId == null) listing.provenance else null,
                price = if (orderId == null) price else null,
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isBusyAction = false,
                        selectedMarketListing = null,
                        selectedOrderbook = null,
                        snackbarMessage = "购买成功：「${listing.filmName}」(${listing.rarity.code})",
                    )
                }
                loadHeader()
                loadMarket()
                loadInventory()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusyAction = false, snackbarMessage = err.message ?: "购买失败")
                }
            }
        }
    }

    fun loadMyOrders() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMyOrders = true) }
            repository.fetchMyOrders().onSuccess { orders ->
                _uiState.update { it.copy(myOrders = orders, isLoadingMyOrders = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoadingMyOrders = false, snackbarMessage = err.message ?: "获取挂单失败")
                }
            }
        }
    }

    fun cancelOrder(order: CardMarketOrder) {
        val id = order.orderId.toLongOrNull() ?: return
        if (_uiState.value.isBusyAction) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyAction = true) }
            repository.cancelOrder(id).onSuccess {
                _uiState.update {
                    it.copy(isBusyAction = false, snackbarMessage = "已撤销挂单 #${order.orderId}")
                }
                loadMyOrders()
                loadInventory()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusyAction = false, snackbarMessage = err.message ?: "撤单失败")
                }
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    companion object {
        fun factory(repository: MTeamCardRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CardsViewModel(repository) as T
                }
            }
    }
}
