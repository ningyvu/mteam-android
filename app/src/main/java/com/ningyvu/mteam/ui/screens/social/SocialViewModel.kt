package com.ningyvu.mteam.ui.screens.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ningyvu.mteam.data.model.CustomMessageBox
import com.ningyvu.mteam.data.model.FriendEntry
import com.ningyvu.mteam.data.model.MemberBaseInfo
import com.ningyvu.mteam.data.model.MessageBoxType
import com.ningyvu.mteam.data.model.MessageItem
import com.ningyvu.mteam.data.model.MessageStats
import com.ningyvu.mteam.data.repository.MTeamSocialRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SocialTab(val label: String) {
    INBOX("收件箱"),
    SYSTEM("系统通知"),
    OUTBOX("发件箱"),
    FRIENDS("好友"),
}

enum class FriendSectionMode(val label: String) {
    FRIENDS("好友"),
    BLOCKS("黑名单"),
}

data class ComposeDraft(
    val refId: Long? = null,
    val toUid: String = "",
    val toUsername: String? = null,
    val title: String = "",
    val isReply: Boolean = false,
)

data class SocialUiState(
    val activeTab: SocialTab = SocialTab.INBOX,
    val stats: MessageStats = MessageStats(),
    val customBoxes: List<CustomMessageBox> = emptyList(),
    val selectedInboxBoxId: Long = MessageBoxType.INBOX.boxId,
    // Messages list
    val messages: List<MessageItem> = emptyList(),
    val pageNumber: Int = 1,
    val totalPages: Int = 1,
    val totalMessages: Int = 0,
    val keyword: String = "",
    val onlyUnread: Boolean = false,
    val isLoadingMessages: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val messagesError: String? = null,
    // Message detail
    val openedMessage: MessageItem? = null,
    val isLoadingDetail: Boolean = false,
    val detailError: String? = null,
    // Compose / Reply
    val composeDraft: ComposeDraft? = null,
    val isSending: Boolean = false,
    // Friends & Blocks
    val friendSectionMode: FriendSectionMode = FriendSectionMode.FRIENDS,
    val friends: List<FriendEntry> = emptyList(),
    val blocks: List<FriendEntry> = emptyList(),
    val isLoadingFriends: Boolean = false,
    val friendsError: String? = null,
    val isSubmittingAction: Boolean = false,
    // Member lookup preview (for compose or add friend/block dialogs)
    val lookedUpMember: MemberBaseInfo? = null,
    val lookupError: String? = null,
    val isLookingUpMember: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val hasMoreMessages: Boolean
        get() = pageNumber < totalPages

    val activeBoxId: Long
        get() = when (activeTab) {
            SocialTab.INBOX -> selectedInboxBoxId
            SocialTab.SYSTEM -> MessageBoxType.SYSTEM.boxId
            SocialTab.OUTBOX -> MessageBoxType.OUTBOX.boxId
            SocialTab.FRIENDS -> MessageBoxType.INBOX.boxId
        }
}

class SocialViewModel(
    private val repository: MTeamSocialRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SocialUiState())
    val uiState: StateFlow<SocialUiState> = _uiState.asStateFlow()

    private var initialLoaded = false
    private var friendsLoaded = false

    fun refreshStats() {
        viewModelScope.launch {
            repository.fetchMessageStats().onSuccess { stats ->
                _uiState.update { it.copy(stats = stats) }
            }
        }
    }

    fun ensureLoaded() {
        if (initialLoaded) {
            refreshStats()
            return
        }
        initialLoaded = true
        refreshStats()
        loadCustomBoxes()
        loadMessages(reset = true, isRefresh = false)
    }

    fun selectTab(tab: SocialTab) {
        val current = _uiState.value.activeTab
        if (current == tab) return
        _uiState.update {
            it.copy(
                activeTab = tab,
                onlyUnread = if (tab == SocialTab.OUTBOX) false else it.onlyUnread,
                messagesError = null,
            )
        }
        if (tab == SocialTab.FRIENDS) {
            if (!friendsLoaded) {
                loadFriendsAndBlocks(isRefresh = false)
            }
        } else {
            loadMessages(reset = true, isRefresh = false)
        }
        refreshStats()
    }

    fun selectInboxBox(boxId: Long) {
        if (_uiState.value.selectedInboxBoxId == boxId && _uiState.value.activeTab == SocialTab.INBOX) return
        _uiState.update { it.copy(selectedInboxBoxId = boxId) }
        loadMessages(reset = true, isRefresh = false)
    }

    fun updateKeyword(keyword: String) {
        _uiState.update { it.copy(keyword = keyword) }
    }

    fun submitSearch() {
        if (_uiState.value.activeTab != SocialTab.FRIENDS) {
            loadMessages(reset = true, isRefresh = false)
        }
    }

    fun clearSearch() {
        if (_uiState.value.keyword.isNotEmpty()) {
            _uiState.update { it.copy(keyword = "") }
            loadMessages(reset = true, isRefresh = false)
        }
    }

    fun toggleOnlyUnread() {
        if (_uiState.value.activeTab == SocialTab.OUTBOX) return
        _uiState.update { it.copy(onlyUnread = !it.onlyUnread) }
        loadMessages(reset = true, isRefresh = false)
    }

    fun refreshCurrentTab() {
        refreshStats()
        if (_uiState.value.activeTab == SocialTab.FRIENDS) {
            loadFriendsAndBlocks(isRefresh = true)
        } else {
            if (_uiState.value.activeTab == SocialTab.INBOX) {
                loadCustomBoxes()
            }
            loadMessages(reset = true, isRefresh = true)
        }
    }

    fun loadMoreMessages() {
        val st = _uiState.value
        if (st.activeTab == SocialTab.FRIENDS || st.isLoadingMessages || st.isLoadingMore || !st.hasMoreMessages) {
            return
        }
        val nextPage = st.pageNumber + 1
        val boxId = st.activeBoxId
        val keyword = st.keyword
        val onlyUnread = st.onlyUnread && st.activeTab != SocialTab.OUTBOX

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            repository.searchMessages(
                boxId = boxId,
                pageNumber = nextPage,
                pageSize = 20,
                keyword = keyword,
                onlyUnread = onlyUnread,
            ).onSuccess { page ->
                _uiState.update { state ->
                    if (state.activeBoxId != boxId) return@update state.copy(isLoadingMore = false)
                    val existingIds = state.messages.map { it.id }.toHashSet()
                    val appended = state.messages + page.items.filter { it.id !in existingIds }
                    state.copy(
                        messages = appended,
                        pageNumber = page.pageNumber,
                        totalPages = page.totalPages,
                        totalMessages = page.total,
                        isLoadingMore = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        snackbarMessage = err.message ?: "加载更多消息失败",
                    )
                }
            }
        }
    }

    private fun loadCustomBoxes() {
        viewModelScope.launch {
            repository.fetchCustomBoxes().onSuccess { boxes ->
                _uiState.update { it.copy(customBoxes = boxes) }
            }
        }
    }

    private fun loadMessages(reset: Boolean, isRefresh: Boolean) {
        val st = _uiState.value
        val boxId = st.activeBoxId
        val keyword = st.keyword
        val onlyUnread = st.onlyUnread && st.activeTab != SocialTab.OUTBOX

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingMessages = !isRefresh && (reset || it.messages.isEmpty()),
                    isRefreshing = isRefresh,
                    messagesError = null,
                )
            }
            repository.searchMessages(
                boxId = boxId,
                pageNumber = 1,
                pageSize = 20,
                keyword = keyword,
                onlyUnread = onlyUnread,
            ).onSuccess { page ->
                _uiState.update { state ->
                    if (state.activeBoxId != boxId) {
                        return@update state.copy(isLoadingMessages = false, isRefreshing = false)
                    }
                    state.copy(
                        messages = page.items,
                        pageNumber = page.pageNumber,
                        totalPages = page.totalPages,
                        totalMessages = page.total,
                        isLoadingMessages = false,
                        isRefreshing = false,
                        messagesError = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingMessages = false,
                        isRefreshing = false,
                        messagesError = err.message ?: "加载消息失败",
                    )
                }
            }
        }
    }

    fun openMessage(item: MessageItem) {
        val isOutbox = _uiState.value.activeTab == SocialTab.OUTBOX
        _uiState.update {
            it.copy(
                openedMessage = item,
                isLoadingDetail = item.context.isBlank(),
                detailError = null,
            )
        }
        viewModelScope.launch {
            repository.readMessage(item.id).onSuccess { full ->
                _uiState.update { state ->
                    if (state.openedMessage?.id != item.id) return@update state
                    state.copy(
                        openedMessage = full.copy(
                            senderName = full.senderName ?: item.senderName,
                            receiverName = full.receiverName ?: item.receiverName,
                        ),
                        isLoadingDetail = false,
                        detailError = null,
                    )
                }
                if ((item.unread || full.unread) && !isOutbox) {
                    markReadInternal(listOf(item.id), silent = true)
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    if (state.openedMessage?.id != item.id) return@update state
                    state.copy(
                        isLoadingDetail = false,
                        detailError = err.message ?: "读取消息正文失败",
                    )
                }
            }
        }
    }

    fun closeMessageDetail() {
        _uiState.update { it.copy(openedMessage = null, isLoadingDetail = false, detailError = null) }
    }

    fun markMessageRead(msgId: Long) {
        viewModelScope.launch {
            markReadInternal(listOf(msgId), silent = false)
        }
    }

    fun markCurrentPageAllRead() {
        val unreadIds = _uiState.value.messages.filter { it.unread }.map { it.id }
        if (unreadIds.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "当前列表没有未读消息") }
            return
        }
        viewModelScope.launch {
            markReadInternal(unreadIds, silent = false)
        }
    }

    private suspend fun markReadInternal(msgIds: List<Long>, silent: Boolean) {
        repository.markMessagesRead(msgIds).onSuccess {
            val idSet = msgIds.toHashSet()
            _uiState.update { state ->
                val updatedList = state.messages.map { m ->
                    if (m.id in idSet) m.copy(unread = false) else m
                }
                val updatedOpened = state.openedMessage?.let { opened ->
                    if (opened.id in idSet) opened.copy(unread = false) else opened
                }
                state.copy(
                    messages = updatedList,
                    openedMessage = updatedOpened,
                    snackbarMessage = if (silent) state.snackbarMessage else "已标记为已读",
                )
            }
            refreshStats()
        }.onFailure { err ->
            if (!silent) {
                _uiState.update { it.copy(snackbarMessage = err.message ?: "标记已读失败") }
            }
        }
    }

    fun deleteMessage(msgId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true) }
            repository.deleteMessages(listOf(msgId)).onSuccess {
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.filterNot { it.id == msgId },
                        openedMessage = if (state.openedMessage?.id == msgId) null else state.openedMessage,
                        isSubmittingAction = false,
                        snackbarMessage = "消息已删除",
                    )
                }
                refreshStats()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        snackbarMessage = err.message ?: "删除失败",
                    )
                }
            }
        }
    }

    fun openComposeNew(toUid: Long? = null, toUsername: String? = null) {
        _uiState.update {
            it.copy(
                composeDraft = ComposeDraft(
                    toUid = toUid?.toString().orEmpty(),
                    toUsername = toUsername,
                    title = "",
                    isReply = false,
                ),
                lookedUpMember = null,
                lookupError = null,
            )
        }
    }

    fun openReply(message: MessageItem) {
        val targetUid = message.senderUidLong ?: return
        val replyTitle = if (message.title.startsWith("Re:", ignoreCase = true)) {
            message.title
        } else {
            "Re: ${message.displayTitle}"
        }
        _uiState.update {
            it.copy(
                composeDraft = ComposeDraft(
                    refId = message.id,
                    toUid = targetUid.toString(),
                    toUsername = message.senderName,
                    title = replyTitle,
                    isReply = true,
                ),
                lookedUpMember = null,
                lookupError = null,
            )
        }
    }

    fun closeCompose() {
        _uiState.update {
            it.copy(
                composeDraft = null,
                lookedUpMember = null,
                lookupError = null,
                isLookingUpMember = false,
            )
        }
    }

    fun submitCompose(
        toUidText: String,
        title: String,
        content: String,
        saveToOutbox: Boolean,
    ) {
        val toUid = toUidText.trim().toLongOrNull()
        if (toUid == null || toUid <= 0L) {
            _uiState.update { it.copy(snackbarMessage = "请输入有效的收件人 UID") }
            return
        }
        if (title.trim().isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "请输入消息主题") }
            return
        }
        if (content.trim().isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "请输入消息内容") }
            return
        }

        val draft = _uiState.value.composeDraft
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true) }
            val result = if (draft?.isReply == true && draft.refId != null) {
                repository.replyMessage(
                    refId = draft.refId,
                    toUid = toUid,
                    title = title,
                    content = content,
                    saveToOutbox = saveToOutbox,
                )
            } else {
                repository.sendMessage(
                    toUid = toUid,
                    title = title,
                    content = content,
                    saveToOutbox = saveToOutbox,
                )
            }

            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isSending = false,
                        composeDraft = null,
                        snackbarMessage = if (draft?.isReply == true) "回复已发送" else "私信已发送",
                    )
                }
                if (_uiState.value.activeTab == SocialTab.OUTBOX) {
                    loadMessages(reset = true, isRefresh = false)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSending = false,
                        snackbarMessage = err.message ?: "发送失败",
                    )
                }
            }
        }
    }

    // --- Friends & Blocks ---

    fun selectFriendSectionMode(mode: FriendSectionMode) {
        _uiState.update { it.copy(friendSectionMode = mode) }
    }

    fun loadFriendsAndBlocks(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingFriends = !isRefresh && !friendsLoaded,
                    isRefreshing = isRefresh,
                    friendsError = null,
                )
            }
            coroutineScope {
                val friendsDeferred = async { repository.fetchFriends() }
                val blocksDeferred = async { repository.fetchBlocks() }
                val friendsRes = friendsDeferred.await()
                val blocksRes = blocksDeferred.await()

                val firstError = friendsRes.exceptionOrNull() ?: blocksRes.exceptionOrNull()
                if (friendsRes.isSuccess || blocksRes.isSuccess) {
                    friendsLoaded = true
                }
                _uiState.update { state ->
                    state.copy(
                        friends = friendsRes.getOrElse { state.friends },
                        blocks = blocksRes.getOrElse { state.blocks },
                        isLoadingFriends = false,
                        isRefreshing = false,
                        friendsError = if (friendsRes.isFailure && blocksRes.isFailure) {
                            firstError?.message ?: "加载好友数据失败"
                        } else {
                            null
                        },
                        snackbarMessage = if (friendsRes.isFailure xor blocksRes.isFailure) {
                            firstError?.message
                        } else {
                            state.snackbarMessage
                        },
                    )
                }
            }
        }
    }

    fun addFriend(uidText: String) {
        val uid = uidText.trim().toLongOrNull()
        if (uid == null || uid <= 0L) {
            _uiState.update { it.copy(snackbarMessage = "请输入有效的用户 UID") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true) }
            repository.addFriend(uid).onSuccess {
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        snackbarMessage = "已添加好友 (UID $uid)",
                    )
                }
                loadFriendsAndBlocks(isRefresh = false)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        snackbarMessage = err.message ?: "添加好友失败",
                    )
                }
            }
        }
    }

    fun removeFriend(entry: FriendEntry) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true) }
            repository.removeFriend(entry.memberId).onSuccess {
                _uiState.update { state ->
                    state.copy(
                        friends = state.friends.filterNot { it.memberId == entry.memberId },
                        isSubmittingAction = false,
                        snackbarMessage = "已删除好友 ${entry.displayName}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        snackbarMessage = err.message ?: "删除好友失败",
                    )
                }
            }
        }
    }

    fun addBlock(uidText: String) {
        val uid = uidText.trim().toLongOrNull()
        if (uid == null || uid <= 0L) {
            _uiState.update { it.copy(snackbarMessage = "请输入有效的用户 UID") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true) }
            repository.addBlock(uid).onSuccess {
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        snackbarMessage = "已将 UID $uid 加入黑名单",
                    )
                }
                loadFriendsAndBlocks(isRefresh = false)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        snackbarMessage = err.message ?: "加入黑名单失败",
                    )
                }
            }
        }
    }

    fun removeBlock(entry: FriendEntry) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true) }
            repository.removeBlock(entry.memberId).onSuccess {
                _uiState.update { state ->
                    state.copy(
                        blocks = state.blocks.filterNot { it.memberId == entry.memberId },
                        isSubmittingAction = false,
                        snackbarMessage = "已将 ${entry.displayName} 移出黑名单",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        snackbarMessage = err.message ?: "移出黑名单失败",
                    )
                }
            }
        }
    }

    fun lookupMember(uidText: String) {
        val uid = uidText.trim().toLongOrNull()
        if (uid == null || uid <= 0L) {
            _uiState.update { it.copy(lookedUpMember = null, lookupError = "请输入有效的数字 UID") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLookingUpMember = true, lookupError = null, lookedUpMember = null) }
            repository.lookupMember(uid).onSuccess { info ->
                _uiState.update { it.copy(isLookingUpMember = false, lookedUpMember = info, lookupError = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLookingUpMember = false,
                        lookedUpMember = null,
                        lookupError = err.message ?: "查询用户失败",
                    )
                }
            }
        }
    }

    fun clearMemberLookup() {
        _uiState.update { it.copy(lookedUpMember = null, lookupError = null, isLookingUpMember = false) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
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
