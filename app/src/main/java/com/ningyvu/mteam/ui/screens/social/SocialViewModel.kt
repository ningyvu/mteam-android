package com.ningyvu.mteam.ui.screens.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ningyvu.mteam.data.model.MessageStats
import com.ningyvu.mteam.data.repository.MTeamSocialRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SocialTab(val label: String, val webPath: String) {
    INBOX("收件箱", "/message/1"),
    SYSTEM("系统通知", "/message/-2"),
    OUTBOX("发件箱", "/message/-1"),
    FRIENDS("好友", "/friends"),
}

data class SocialUiState(
    val activeTab: SocialTab = SocialTab.INBOX,
    val stats: MessageStats = MessageStats(),
    val isRefreshingStats: Boolean = false,
)

class SocialViewModel(
    private val repository: MTeamSocialRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SocialUiState())
    val uiState: StateFlow<SocialUiState> = _uiState.asStateFlow()

    private var delayedRefreshJob: Job? = null

    fun selectTab(tab: SocialTab) {
        _uiState.update { it.copy(activeTab = tab) }
        refreshStats()
    }

    fun refreshStats() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingStats = true) }
            repository.fetchMessageStats()
                .onSuccess { stats ->
                    _uiState.update { it.copy(stats = stats, isRefreshingStats = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isRefreshingStats = false) }
                }
        }
    }

    /**
     * Debounced stats refresh triggered after WebView navigation (e.g., opening a message
     * marks it read on the server, so refreshing ~1.2s later updates native unread badges).
     */
    fun scheduleStatsRefresh(delayMs: Long = 1200L) {
        delayedRefreshJob?.cancel()
        delayedRefreshJob = viewModelScope.launch {
            delay(delayMs)
            refreshStats()
        }
    }

    companion object {
        fun factory(repository: MTeamSocialRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SocialViewModel(repository) as T
                }
            }
    }
}
