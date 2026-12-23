package com.ningyvu.mteam.ui.screens.detail

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ningyvu.mteam.data.model.TorrentComment
import com.ningyvu.mteam.data.model.TorrentDetail
import com.ningyvu.mteam.data.model.TorrentItem
import com.ningyvu.mteam.data.remote.MTeamNetworkClient
import com.ningyvu.mteam.data.repository.MTeamRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TorrentDetailUiState(
    val detail: TorrentDetail? = null,
    val isLoadingDetail: Boolean = true,
    val detailError: String? = null,
    val comments: List<TorrentComment> = emptyList(),
    val commentsPage: Int = 1,
    val commentsTotalPages: Int = 1,
    val commentsTotal: Int = 0,
    val isLoadingComments: Boolean = false,
    val isDownloadingTorrent: Boolean = false,
    val isCopyingLink: Boolean = false,
    val isTogglingFavorite: Boolean = false,
    val snackbarMessage: String? = null,
    val copiedLinkEvent: String? = null,
) {
    val canLoadMoreComments: Boolean
        get() = !isLoadingComments && commentsPage < commentsTotalPages
}

class TorrentDetailViewModel(
    private val torrentId: String,
    private val previewItem: TorrentItem?,
    private val repository: MTeamRepository,
    private val networkClient: MTeamNetworkClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TorrentDetailUiState(
            detail = previewItem?.let {
                TorrentDetail(
                    id = it.id,
                    name = it.name,
                    smallDescr = it.smallDescr,
                    descr = "",
                    sizeBytes = it.sizeBytes,
                    seeders = it.seeders,
                    leechers = it.leechers,
                    comments = it.comments,
                    discount = it.discount,
                    discountEndTime = it.discountEndTime,
                    isTop = it.isTop,
                    imageList = it.imageList,
                    tags = it.tags,
                    isCollected = it.isCollected,
                    createdDate = it.createdDate,
                    doubanRating = it.doubanRating,
                    imdbRating = it.imdbRating,
                )
            }
        )
    )
    val uiState: StateFlow<TorrentDetailUiState> = _uiState.asStateFlow()

    init {
        loadDetail()
        loadComments(page = 1)
    }

    fun loadDetail() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDetail = true, detailError = null) }
            val result = repository.fetchTorrentDetail(torrentId, fallback = previewItem)
            result.onSuccess { detail ->
                _uiState.update {
                    it.copy(
                        detail = detail,
                        isLoadingDetail = false,
                        detailError = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingDetail = false,
                        detailError = err.message ?: "获取详情失败",
                    )
                }
            }
        }
    }

    fun loadComments(page: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingComments = true) }
            val result = repository.fetchComments(torrentId = torrentId, pageNumber = page, pageSize = 20)
            result.onSuccess { list ->
                _uiState.update { current ->
                    val merged = if (page == 1) {
                        list.comments
                    } else {
                        val existing = current.comments.mapTo(HashSet()) { it.id }
                        current.comments + list.comments.filterNot { it.id in existing }
                    }
                    current.copy(
                        comments = merged,
                        commentsPage = list.pageNumber,
                        commentsTotalPages = list.totalPages.coerceAtLeast(1),
                        commentsTotal = list.total,
                        isLoadingComments = false,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingComments = false) }
            }
        }
    }

    fun toggleFavorite(onStatusChanged: (String, Boolean) -> Unit) {
        val currentDetail = _uiState.value.detail ?: return
        if (_uiState.value.isTogglingFavorite) return
        val next = !currentDetail.isCollected
        _uiState.update {
            it.copy(
                isTogglingFavorite = true,
                detail = currentDetail.copy(isCollected = next),
            )
        }
        viewModelScope.launch {
            val result = repository.toggleCollection(torrentId, next)
            result.onSuccess {
                onStatusChanged(torrentId, next)
                _uiState.update {
                    it.copy(
                        isTogglingFavorite = false,
                        snackbarMessage = if (next) "已加入收藏" else "已取消收藏",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTogglingFavorite = false,
                        detail = currentDetail,
                        snackbarMessage = err.message ?: "收藏操作失败",
                    )
                }
            }
        }
    }

    fun copyDownloadLink() {
        if (_uiState.value.isCopyingLink) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCopyingLink = true) }
            val result = repository.generateDownloadUrl(torrentId)
            result.onSuccess { url ->
                _uiState.update {
                    it.copy(
                        isCopyingLink = false,
                        copiedLinkEvent = url,
                        snackbarMessage = "已生成并复制下载链接",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCopyingLink = false,
                        snackbarMessage = err.message ?: "生成下载链接失败",
                    )
                }
            }
        }
    }

    fun downloadTorrentFile(context: Context) {
        if (_uiState.value.isDownloadingTorrent) return
        val name = _uiState.value.detail?.name?.ifBlank { "mteam_$torrentId" } ?: "mteam_$torrentId"
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingTorrent = true) }
            val linkResult = repository.generateDownloadUrl(torrentId)
            linkResult.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDownloadingTorrent = false,
                        snackbarMessage = err.message ?: "获取下载链接失败",
                    )
                }
                return@launch
            }
            val url = linkResult.getOrThrow()
            val saveResult = networkClient.downloadTorrentToDownloads(
                context = context,
                downloadUrl = url,
                suggestedName = name,
            )
            saveResult.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isDownloadingTorrent = false,
                        snackbarMessage = "已保存到 ${saved.locationLabel}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDownloadingTorrent = false,
                        snackbarMessage = err.message ?: "下载种子文件失败",
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun consumeCopiedLink() {
        _uiState.update { it.copy(copiedLinkEvent = null) }
    }

    companion object {
        fun factory(
            torrentId: String,
            previewItem: TorrentItem?,
            repository: MTeamRepository,
            networkClient: MTeamNetworkClient,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TorrentDetailViewModel(torrentId, previewItem, repository, networkClient) as T
            }
        }
    }
}
