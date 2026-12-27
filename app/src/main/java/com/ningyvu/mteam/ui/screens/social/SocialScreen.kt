package com.ningyvu.mteam.ui.screens.social

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ningyvu.mteam.data.model.FriendEntry
import com.ningyvu.mteam.data.model.MemberBaseInfo
import com.ningyvu.mteam.data.model.MessageBoxType
import com.ningyvu.mteam.data.model.MessageItem
import com.ningyvu.mteam.ui.components.BbCodeContent
import com.ningyvu.mteam.ui.components.ImagePreviewOverlay
import com.ningyvu.mteam.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialScreen(
    viewModel: SocialViewModel,
    scrollToTopTrigger: Int = 0,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val messageListState = rememberLazyListState()
    val friendListState = rememberLazyListState()

    var showAddRelationDialog by remember { mutableStateOf<FriendSectionMode?>(null) }
    var confirmDeleteMessage by remember { mutableStateOf<MessageItem?>(null) }
    var confirmRemoveFriend by remember { mutableStateOf<FriendEntry?>(null) }
    var confirmRemoveBlock by remember { mutableStateOf<FriendEntry?>(null) }

    LaunchedEffect(Unit) {
        viewModel.ensureLoaded()
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            if (state.activeTab == SocialTab.FRIENDS) {
                friendListState.animateScrollToItem(0)
            } else {
                messageListState.animateScrollToItem(0)
            }
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    // Message Detail Full-Screen Dialog
    state.openedMessage?.let { opened ->
        val isFriend = state.friends.any { it.memberId == opened.senderUidLong }
        MessageDetailDialog(
            message = opened,
            isOutbox = state.activeTab == SocialTab.OUTBOX,
            isLoading = state.isLoadingDetail,
            error = state.detailError,
            isAlreadyFriend = isFriend,
            onDismiss = viewModel::closeMessageDetail,
            onReply = { viewModel.openReply(opened) },
            onDelete = { confirmDeleteMessage = opened },
            onMarkRead = { viewModel.markMessageRead(opened.id) },
            onAddFriend = { uid -> viewModel.addFriend(uid.toString()) },
        )
    }

    // Compose / Reply Dialog
    state.composeDraft?.let { draft ->
        ComposeMessageDialog(
            draft = draft,
            isSending = state.isSending,
            lookedUpMember = state.lookedUpMember,
            lookupError = state.lookupError,
            isLookingUp = state.isLookingUpMember,
            onLookupMember = viewModel::lookupMember,
            onDismiss = viewModel::closeCompose,
            onSend = { toUid, title, content, saveMsg ->
                viewModel.submitCompose(toUid, title, content, saveMsg)
            },
        )
    }

    // Add Friend / Block Dialog
    showAddRelationDialog?.let { mode ->
        AddRelationDialog(
            mode = mode,
            isSubmitting = state.isSubmittingAction,
            lookedUpMember = state.lookedUpMember,
            lookupError = state.lookupError,
            isLookingUp = state.isLookingUpMember,
            onLookupMember = viewModel::lookupMember,
            onDismiss = {
                viewModel.clearMemberLookup()
                showAddRelationDialog = null
            },
            onConfirm = { uidText ->
                if (mode == FriendSectionMode.FRIENDS) {
                    viewModel.addFriend(uidText)
                } else {
                    viewModel.addBlock(uidText)
                }
                viewModel.clearMemberLookup()
                showAddRelationDialog = null
            },
        )
    }

    // Confirm delete message
    confirmDeleteMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteMessage = null },
            title = { Text("删除消息") },
            text = { Text("确定要删除「${target.displayTitle}」吗？删除后无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMessage(target.id)
                        confirmDeleteMessage = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteMessage = null }) {
                    Text("取消")
                }
            },
        )
    }

    // Confirm remove friend
    confirmRemoveFriend?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmRemoveFriend = null },
            title = { Text("删除好友") },
            text = { Text("确定要将 ${entry.displayName} (UID ${entry.memberId}) 从好友列表移除吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeFriend(entry)
                        confirmRemoveFriend = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("移除")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveFriend = null }) { Text("取消") }
            },
        )
    }

    // Confirm remove block
    confirmRemoveBlock?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmRemoveBlock = null },
            title = { Text("移出黑名单") },
            text = { Text("确定要将 ${entry.displayName} (UID ${entry.memberId}) 移出黑名单吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeBlock(entry)
                        confirmRemoveBlock = null
                    },
                ) {
                    Text("移出")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveBlock = null }) { Text("取消") }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("消息与好友", fontWeight = FontWeight.SemiBold) },
                actions = {
                    if (state.activeTab == SocialTab.INBOX || state.activeTab == SocialTab.SYSTEM) {
                        val hasUnreadInList = state.messages.any { it.unread }
                        if (hasUnreadInList) {
                            IconButton(onClick = viewModel::markCurrentPageAllRead) {
                                Icon(Icons.Default.DoneAll, contentDescription = "本页全部标为已读")
                            }
                        }
                    }
                    IconButton(onClick = viewModel::refreshCurrentTab) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
        floatingActionButton = {
            if (state.activeTab == SocialTab.FRIENDS) {
                FloatingActionButton(
                    onClick = {
                        viewModel.clearMemberLookup()
                        showAddRelationDialog = state.friendSectionMode
                    },
                ) {
                    Icon(
                        imageVector = if (state.friendSectionMode == FriendSectionMode.FRIENDS) {
                            Icons.Default.PersonAdd
                        } else {
                            Icons.Default.Block
                        },
                        contentDescription = if (state.friendSectionMode == FriendSectionMode.FRIENDS) {
                            "添加好友"
                        } else {
                            "加入黑名单"
                        },
                    )
                }
            } else {
                FloatingActionButton(onClick = { viewModel.openComposeNew() }) {
                    Icon(Icons.Default.Edit, contentDescription = "写私信")
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(selectedTabIndex = state.activeTab.ordinal) {
                SocialTab.entries.forEach { tab ->
                    val badgeCount = when (tab) {
                        SocialTab.INBOX -> state.stats.unreadPm
                        SocialTab.SYSTEM -> state.stats.unreadSystem
                        else -> 0
                    }
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 13.sp,
                                )
                                if (badgeCount > 0) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.error,
                                        shape = CircleShape,
                                    ) {
                                        Text(
                                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                            color = MaterialTheme.colorScheme.onError,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
            }

            if (state.activeTab == SocialTab.FRIENDS) {
                FriendsTabContent(
                    state = state,
                    listState = friendListState,
                    onSelectMode = viewModel::selectFriendSectionMode,
                    onRefresh = viewModel::refreshCurrentTab,
                    onSendMessage = { entry ->
                        viewModel.openComposeNew(toUid = entry.memberId, toUsername = entry.username)
                    },
                    onRemoveFriend = { confirmRemoveFriend = it },
                    onRemoveBlock = { confirmRemoveBlock = it },
                    onAddClick = {
                        viewModel.clearMemberLookup()
                        showAddRelationDialog = state.friendSectionMode
                    },
                )
            } else {
                MessagesTabContent(
                    state = state,
                    listState = messageListState,
                    onSelectInboxBox = viewModel::selectInboxBox,
                    onKeywordChange = viewModel::updateKeyword,
                    onSearchSubmit = viewModel::submitSearch,
                    onClearSearch = viewModel::clearSearch,
                    onToggleOnlyUnread = viewModel::toggleOnlyUnread,
                    onRefresh = viewModel::refreshCurrentTab,
                    onLoadMore = viewModel::loadMoreMessages,
                    onMessageClick = viewModel::openMessage,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessagesTabContent(
    state: SocialUiState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onSelectInboxBox: (Long) -> Unit,
    onKeywordChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onClearSearch: () -> Unit,
    onToggleOnlyUnread: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onMessageClick: (MessageItem) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasMoreMessages, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMoreMessages && !state.isLoadingMore) {
            onLoadMore()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact search & filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.keyword,
                onValueChange = onKeywordChange,
                placeholder = { Text("搜索消息标题或内容…", maxLines = 1, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (state.keyword.isNotEmpty()) {
                        IconButton(onClick = onClearSearch) {
                            Icon(Icons.Default.Close, contentDescription = "清除", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        onSearchSubmit()
                    },
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            )

            if (state.activeTab != SocialTab.OUTBOX) {
                FilterChip(
                    selected = state.onlyUnread,
                    onClick = onToggleOnlyUnread,
                    label = { Text("仅未读", fontSize = 12.sp) },
                )
            }
        }

        // Custom boxes row if user has custom folders under Inbox
        if (state.activeTab == SocialTab.INBOX && state.customBoxes.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.selectedInboxBoxId == MessageBoxType.INBOX.boxId,
                        onClick = { onSelectInboxBox(MessageBoxType.INBOX.boxId) },
                        label = { Text("默认收件箱", fontSize = 12.sp) },
                    )
                }
                items(state.customBoxes, key = { it.id }) { box ->
                    FilterChip(
                        selected = state.selectedInboxBoxId == box.id,
                        onClick = { onSelectInboxBox(box.id) },
                        label = { Text(box.name, fontSize = 12.sp) },
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoadingMessages && state.messages.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.messagesError != null && state.messages.isEmpty() -> {
                    ErrorEmptyView(
                        message = state.messagesError,
                        actionLabel = "重试",
                        onAction = onRefresh,
                    )
                }
                state.messages.isEmpty() -> {
                    val emptyLabel = when {
                        state.onlyUnread -> "暂无未读消息"
                        state.keyword.isNotBlank() -> "未找到匹配「${state.keyword}」的消息"
                        state.activeTab == SocialTab.SYSTEM -> "暂无系统通知"
                        state.activeTab == SocialTab.OUTBOX -> "发件箱为空"
                        else -> "收件箱为空"
                    }
                    EmptyStateView(
                        icon = if (state.activeTab == SocialTab.SYSTEM) {
                            Icons.Default.Notifications
                        } else {
                            Icons.Default.Mail
                        },
                        message = emptyLabel,
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.messages, key = { it.id }) { item ->
                            MessageRowCard(
                                item = item,
                                isOutbox = state.activeTab == SocialTab.OUTBOX,
                                onClick = { onMessageClick(item) },
                            )
                        }
                        if (state.isLoadingMore) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageRowCard(
    item: MessageItem,
    isOutbox: Boolean,
    onClick: () -> Unit,
) {
    val isUnread = item.unread && !isOutbox
    val containerColor = if (isUnread) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val border = if (isUnread) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    } else {
        null
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isUnread) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.answered) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "已回复",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val peerLabel = when {
                    isOutbox -> "收件人: ${item.receiverName ?: "UID ${item.receiverId}"}"
                    item.isSystem -> "系统通知"
                    else -> item.senderName ?: "UID ${item.senderId}"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Icon(
                        imageVector = if (item.isSystem) Icons.Default.Notifications else Icons.Default.Mail,
                        contentDescription = null,
                        tint = if (item.isSystem) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = peerLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Formatters.formatRelativeTime(item.createdDate),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FriendsTabContent(
    state: SocialUiState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onSelectMode: (FriendSectionMode) -> Unit,
    onRefresh: () -> Unit,
    onSendMessage: (FriendEntry) -> Unit,
    onRemoveFriend: (FriendEntry) -> Unit,
    onRemoveBlock: (FriendEntry) -> Unit,
    onAddClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = state.friendSectionMode == FriendSectionMode.FRIENDS,
                onClick = { onSelectMode(FriendSectionMode.FRIENDS) },
                label = { Text("好友列表 (${state.friends.size})") },
            )
            FilterChip(
                selected = state.friendSectionMode == FriendSectionMode.BLOCKS,
                onClick = { onSelectMode(FriendSectionMode.BLOCKS) },
                label = { Text("黑名单 (${state.blocks.size})") },
            )
        }

        val activeList = if (state.friendSectionMode == FriendSectionMode.FRIENDS) {
            state.friends
        } else {
            state.blocks
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoadingFriends && activeList.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.friendsError != null && activeList.isEmpty() -> {
                    ErrorEmptyView(
                        message = state.friendsError,
                        actionLabel = "重试",
                        onAction = onRefresh,
                    )
                }
                activeList.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (state.friendSectionMode == FriendSectionMode.FRIENDS) {
                                Icons.Default.Group
                            } else {
                                Icons.Default.Block
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (state.friendSectionMode == FriendSectionMode.FRIENDS) {
                                "还没有添加好友"
                            } else {
                                "黑名单为空"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        FilledTonalButton(onClick = onAddClick) {
                            Text(
                                if (state.friendSectionMode == FriendSectionMode.FRIENDS) {
                                    "按 UID 添加好友"
                                } else {
                                    "按 UID 加入黑名单"
                                },
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(activeList, key = { "${state.friendSectionMode.name}_${it.memberId}" }) { entry ->
                            FriendRowCard(
                                entry = entry,
                                isBlock = state.friendSectionMode == FriendSectionMode.BLOCKS,
                                onSendMessage = { onSendMessage(entry) },
                                onRemove = {
                                    if (state.friendSectionMode == FriendSectionMode.FRIENDS) {
                                        onRemoveFriend(entry)
                                    } else {
                                        onRemoveBlock(entry)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendRowCard(
    entry: FriendEntry,
    isBlock: Boolean,
    onSendMessage: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MemberAvatar(
                username = entry.displayName,
                avatarUrl = entry.avatarUrl,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "UID ${entry.memberId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }

                if (!entry.title.isNullOrBlank()) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = if (!entry.lastBrowse.isNullOrBlank()) {
                        "最近活跃: ${Formatters.formatRelativeTime(entry.lastBrowse)}"
                    } else {
                        "最近活跃: --"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!isBlock) {
                IconButton(onClick = onSendMessage) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "发私信",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Default.PersonRemove,
                    contentDescription = if (isBlock) "移出黑名单" else "删除好友",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun MemberAvatar(
    username: String,
    avatarUrl: String?,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = username.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = username,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageDetailDialog(
    message: MessageItem,
    isOutbox: Boolean,
    isLoading: Boolean,
    error: String?,
    isAlreadyFriend: Boolean,
    onDismiss: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onMarkRead: () -> Unit,
    onAddFriend: (Long) -> Unit,
) {
    var previewImages by remember { mutableStateOf<List<String>?>(null) }
    var previewInitialIndex by remember { mutableStateOf(0) }
    var previewSourceBounds by remember { mutableStateOf<Rect?>(null) }
    val imageBoundsMap = remember { mutableStateMapOf<String, Rect>() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    contentWindowInsets = WindowInsets.statusBars,
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = if (message.isSystem) "系统通知" else "站内信详情",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = onDismiss) {
                                    Icon(Icons.Default.Close, contentDescription = "关闭")
                                }
                            },
                            actions = {
                                if (message.unread && !isOutbox) {
                                    IconButton(onClick = onMarkRead) {
                                        Icon(Icons.Default.DoneAll, contentDescription = "标记已读")
                                    }
                                }
                                IconButton(onClick = onDelete) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "删除",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            },
                        )
                    },
                    bottomBar = {
                        if (!message.isSystem && !isOutbox && message.senderUidLong != null) {
                            Surface(
                                tonalElevation = 3.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (!isAlreadyFriend) {
                                        OutlinedButton(
                                            onClick = { onAddFriend(message.senderUidLong!!) },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("加好友")
                                        }
                                    }
                                    Button(
                                        onClick = onReply,
                                        modifier = Modifier.weight(1.4f),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("回复私信")
                                    }
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = message.displayTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val senderDisplay = if (message.isSystem) {
                                    "系统"
                                } else {
                                    val name = message.senderName
                                    if (!name.isNullOrBlank()) "$name (UID ${message.senderId})" else "UID ${message.senderId}"
                                }
                                MetadataRow("发件人", senderDisplay)
                                if (message.receiverId.isNotBlank()) {
                                    val receiverDisplay = message.receiverName?.let { "$it (UID ${message.receiverId})" }
                                        ?: "UID ${message.receiverId}"
                                    MetadataRow("收件人", receiverDisplay)
                                }
                                if (message.createdDate.isNotBlank()) {
                                    MetadataRow("时间", message.createdDate)
                                }
                            }
                        }

                        HorizontalDivider()

                        when {
                            isLoading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                            error != null && message.context.isBlank() -> {
                                Text(
                                    text = error,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            else -> {
                                BbCodeContent(
                                    rawText = message.context,
                                    onImageClick = { images, index, bounds ->
                                        previewImages = images
                                        previewInitialIndex = index
                                        previewSourceBounds = bounds
                                    },
                                    onImageBoundsChanged = { url, bounds ->
                                        imageBoundsMap[url] = bounds
                                    },
                                )
                            }
                        }
                    }
                }

                previewImages?.let { imgs ->
                    ImagePreviewOverlay(
                        images = imgs,
                        initialIndex = previewInitialIndex,
                        sourceBounds = previewSourceBounds,
                        boundsLookup = { url -> imageBoundsMap[url] },
                        onDismiss = { previewImages = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp),
        )
        SelectionContainer {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ComposeMessageDialog(
    draft: ComposeDraft,
    isSending: Boolean,
    lookedUpMember: MemberBaseInfo?,
    lookupError: String?,
    isLookingUp: Boolean,
    onLookupMember: (String) -> Unit,
    onDismiss: () -> Unit,
    onSend: (toUid: String, title: String, content: String, saveToOutbox: Boolean) -> Unit,
) {
    var toUid by remember(draft) { mutableStateOf(draft.toUid) }
    var title by remember(draft) { mutableStateOf(draft.title) }
    var content by remember(draft) { mutableStateOf("") }
    var saveToOutbox by remember(draft) { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        title = { Text(if (draft.isReply) "回复私信" else "发送站内私信") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = toUid,
                        onValueChange = { if (!draft.isReply) toUid = it.filter(Char::isDigit) },
                        label = { Text("收件人 UID") },
                        singleLine = true,
                        readOnly = draft.isReply,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    if (!draft.isReply) {
                        FilledTonalButton(
                            onClick = { onLookupMember(toUid) },
                            enabled = toUid.isNotBlank() && !isLookingUp,
                        ) {
                            if (isLookingUp) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("查询")
                            }
                        }
                    }
                }

                val targetHint = draft.toUsername?.takeIf { it.isNotBlank() }?.let { "收件人：$it" }
                    ?: lookedUpMember?.let { "已查到用户：${it.username} (UID ${it.id})" }
                if (targetHint != null) {
                    Text(
                        text = targetHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (lookupError != null) {
                    Text(
                        text = lookupError,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("主题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("正文内容（支持 BBCode / Markdown）") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { saveToOutbox = !saveToOutbox },
                ) {
                    Checkbox(
                        checked = saveToOutbox,
                        onCheckedChange = { saveToOutbox = it },
                    )
                    Text("同时保存到发件箱", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(toUid, title, content, saveToOutbox) },
                enabled = !isSending && toUid.isNotBlank() && title.isNotBlank() && content.isNotBlank(),
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("发送")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSending) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun AddRelationDialog(
    mode: FriendSectionMode,
    isSubmitting: Boolean,
    lookedUpMember: MemberBaseInfo?,
    lookupError: String?,
    isLookingUp: Boolean,
    onLookupMember: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var uidInput by remember { mutableStateOf("") }
    val isFriendMode = mode == FriendSectionMode.FRIENDS

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text(if (isFriendMode) "添加好友" else "加入黑名单") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isFriendMode) {
                        "输入对方 M-Team 用户 UID，可先点击查询核对用户名。"
                    } else {
                        "输入要屏蔽的用户 UID，加入黑名单后将拒收对方私信。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = uidInput,
                        onValueChange = { uidInput = it.filter(Char::isDigit) },
                        label = { Text("用户 UID") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = { onLookupMember(uidInput) },
                        enabled = uidInput.isNotBlank() && !isLookingUp,
                    ) {
                        if (isLookingUp) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("查询")
                        }
                    }
                }
                lookedUpMember?.let { info ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MemberAvatar(username = info.username, avatarUrl = info.avatarUrl)
                            Column {
                                Text(info.username, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "UID ${info.id}" + (info.lastBrowse?.let { " · ${Formatters.formatRelativeTime(it)}" }.orEmpty()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                lookupError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(uidInput) },
                enabled = !isSubmitting && uidInput.isNotBlank(),
            ) {
                Text(if (isFriendMode) "添加" else "确认拉黑")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("取消") }
        },
    )
}

@Composable
private fun EmptyStateView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ErrorEmptyView(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(12.dp))
        FilledTonalButton(onClick = onAction) {
            Text(actionLabel)
        }
    }
}
