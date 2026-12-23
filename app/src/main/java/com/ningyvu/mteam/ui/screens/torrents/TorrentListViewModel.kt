package com.ningyvu.mteam.ui.screens.torrents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ningyvu.mteam.data.model.CategoryGroup
import com.ningyvu.mteam.data.model.CategoryTree
import com.ningyvu.mteam.data.model.DiscountFilter
import com.ningyvu.mteam.data.model.TorrentItem
import com.ningyvu.mteam.data.repository.MTeamRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TorrentListUiState(
    val items: List<TorrentItem> = emptyList(),
    val categoryTree: CategoryTree = CategoryTree.defaultFallback(),
    val selectedGroupId: String = CategoryTree.GROUP_ID_ALL,
    val selectedSubCategoryId: String? = null,
    val discountFilter: DiscountFilter = DiscountFilter.ALL,
    val keyword: String = "",
    val pageNumber: Int = 1,
    val totalPages: Int = 1,
    val total: Int = 0,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val snackbarMessage: String? = null,
    val hasLoadedOnce: Boolean = false,
) {
    val selectedGroup: CategoryGroup
        get() = categoryTree.groups.firstOrNull { it.id == selectedGroupId }
            ?: categoryTree.groups.first()

    val canLoadMore: Boolean
        get() = !isLoading && !isRefreshing && !isLoadingMore && pageNumber < totalPages
}

class TorrentListViewModel(
    private val repository: MTeamRepository,
    val onlyFav: Boolean,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TorrentListUiState())
    val uiState: StateFlow<TorrentListUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null

    init {
        loadCategories()
        loadFirstPage()
    }

    private fun loadCategories() {
        viewModelScope.launch {
            repository.fetchCategoryTree().onSuccess { tree ->
                _uiState.update { current ->
                    val keepGroup = tree.groups.any { it.id == current.selectedGroupId }
                    current.copy(
                        categoryTree = tree,
                        selectedGroupId = if (keepGroup) current.selectedGroupId else CategoryTree.GROUP_ID_ALL,
                        selectedSubCategoryId = if (keepGroup) current.selectedSubCategoryId else null,
                    )
                }
            }
        }
    }

    fun onKeywordChange(newKeyword: String) {
        _uiState.update { it.copy(keyword = newKeyword) }
    }

    fun submitSearch() {
        loadFirstPage()
    }

    fun clearSearch() {
        _uiState.update { it.copy(keyword = "") }
        loadFirstPage()
    }

    fun selectCategoryGroup(groupId: String) {
        val current = _uiState.value
        if (current.selectedGroupId == groupId && current.selectedSubCategoryId == null) return
        _uiState.update {
            it.copy(
                selectedGroupId = groupId,
                selectedSubCategoryId = null,
            )
        }
        loadFirstPage()
    }

    fun selectSubCategory(subCategoryId: String?) {
        if (_uiState.value.selectedSubCategoryId == subCategoryId) return
        _uiState.update { it.copy(selectedSubCategoryId = subCategoryId) }
        loadFirstPage()
    }

    fun ensureAdultVisibility(showAdult: Boolean) {
        if (!showAdult && _uiState.value.selectedGroup.isAdult) {
            selectCategoryGroup(CategoryTree.GROUP_ID_ALL)
        }
    }

    fun selectDiscount(discount: DiscountFilter) {
        if (_uiState.value.discountFilter == discount) return
        _uiState.update { it.copy(discountFilter = discount) }
        loadFirstPage()
    }

    fun refresh() {
        loadCategories()
        loadFirstPage(isPullRefresh = true)
    }

    fun loadFirstPage(isPullRefresh: Boolean = false) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val snapshot = _uiState.value
            val group = snapshot.selectedGroup
            val mode = snapshot.categoryTree.resolveMode(group, snapshot.selectedSubCategoryId)
            val categories = snapshot.categoryTree.resolveCategories(group, snapshot.selectedSubCategoryId)

            _uiState.update {
                it.copy(
                    isLoading = !isPullRefresh && it.items.isEmpty(),
                    isRefreshing = isPullRefresh,
                    error = null,
                )
            }
            val result = repository.searchTorrents(
                mode = if (onlyFav) "normal" else mode,
                categories = if (onlyFav) emptyList() else categories,
                teams = if (onlyFav) emptyList() else group.teams,
                keyword = snapshot.keyword,
                discountFilter = snapshot.discountFilter,
                onlyFav = onlyFav,
                pageNumber = 1,
                pageSize = PAGE_SIZE,
            )
            result.onSuccess { page ->
                _uiState.update {
                    it.copy(
                        items = page.items,
                        pageNumber = page.pageNumber,
                        totalPages = page.totalPages.coerceAtLeast(1),
                        total = page.total,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                        hasLoadedOnce = true,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = err.message ?: "加载失败",
                        hasLoadedOnce = true,
                    )
                }
            }
        }
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (!state.canLoadMore) return
        val nextPage = state.pageNumber + 1
        val group = state.selectedGroup
        val mode = state.categoryTree.resolveMode(group, state.selectedSubCategoryId)
        val categories = state.categoryTree.resolveCategories(group, state.selectedSubCategoryId)

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val result = repository.searchTorrents(
                mode = if (onlyFav) "normal" else mode,
                categories = if (onlyFav) emptyList() else categories,
                teams = if (onlyFav) emptyList() else group.teams,
                keyword = state.keyword,
                discountFilter = state.discountFilter,
                onlyFav = onlyFav,
                pageNumber = nextPage,
                pageSize = PAGE_SIZE,
            )
            result.onSuccess { page ->
                _uiState.update { current ->
                    val existingIds = current.items.mapTo(HashSet()) { it.id }
                    val merged = current.items + page.items.filterNot { it.id in existingIds }
                    current.copy(
                        items = merged,
                        pageNumber = page.pageNumber,
                        totalPages = page.totalPages.coerceAtLeast(1),
                        total = page.total,
                        isLoadingMore = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        snackbarMessage = err.message ?: "加载更多失败",
                    )
                }
            }
        }
    }

    fun toggleFavorite(item: TorrentItem) {
        val targetCollected = !item.isCollected
        _uiState.update { current ->
            val updatedList = if (onlyFav && !targetCollected) {
                current.items.filterNot { it.id == item.id }
            } else {
                current.items.map {
                    if (it.id == item.id) it.copy(isCollected = targetCollected) else it
                }
            }
            current.copy(items = updatedList)
        }

        viewModelScope.launch {
            val result = repository.toggleCollection(item.id, targetCollected)
            result.onSuccess {
                _uiState.update {
                    it.copy(snackbarMessage = if (targetCollected) "已加入收藏" else "已取消收藏")
                }
            }.onFailure { err ->
                _uiState.update { current ->
                    val restored = if (onlyFav && !targetCollected) {
                        listOf(item) + current.items
                    } else {
                        current.items.map {
                            if (it.id == item.id) it.copy(isCollected = item.isCollected) else it
                        }
                    }
                    current.copy(
                        items = restored,
                        snackbarMessage = err.message ?: "收藏操作失败",
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    companion object {
        private const val PAGE_SIZE = 30

        fun factory(repository: MTeamRepository, onlyFav: Boolean): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TorrentListViewModel(repository, onlyFav) as T
                }
            }
    }
}
