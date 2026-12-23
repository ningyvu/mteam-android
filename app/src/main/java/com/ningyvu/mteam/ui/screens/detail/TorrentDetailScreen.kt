package com.ningyvu.mteam.ui.screens.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ningyvu.mteam.data.model.TorrentComment
import com.ningyvu.mteam.ui.components.BadgePill
import com.ningyvu.mteam.ui.components.BbBlockItem
import com.ningyvu.mteam.ui.components.BbCodeContent
import com.ningyvu.mteam.ui.components.ImagePreviewOverlay
import com.ningyvu.mteam.ui.theme.MTeamColors
import com.ningyvu.mteam.util.BbBlock
import com.ningyvu.mteam.util.BbCodeParser
import com.ningyvu.mteam.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TorrentDetailScreen(
    viewModel: TorrentDetailViewModel,
    webDetailUrl: String,
    onBack: () -> Unit,
    onFavoriteChanged: (String, Boolean) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex >= 2 }
    }

    var previewImages by remember { mutableStateOf<List<String>>(emptyList()) }
    var previewIndex by remember { mutableStateOf(0) }
    var previewSourceBounds by remember { mutableStateOf<Rect?>(null) }
    val imageBoundsMap = remember { mutableMapOf<String, Rect>() }

    fun openPreview(images: List<String>, index: Int, bounds: Rect?) {
        previewImages = images
        previewIndex = index
        previewSourceBounds = bounds
    }

    LaunchedEffect(state.copiedLinkEvent) {
        state.copiedLinkEvent?.let { url ->
            clipboardManager.setText(AnnotatedString(url))
            viewModel.consumeCopiedLink()
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.detail?.name ?: "种子详情",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        runCatching { uriHandler.openUri(webDetailUrl) }
                    }) {
                        Icon(
                            imageVector = Icons.Default.OpenInBrowser,
                            contentDescription = "在浏览器中打开",
                        )
                    }
                    state.detail?.let { detail ->
                        IconButton(onClick = { viewModel.toggleFavorite(onFavoriteChanged) }) {
                            Icon(
                                imageVector = if (detail.isCollected) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (detail.isCollected) "取消收藏" else "收藏",
                                tint = if (detail.isCollected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            AnimatedVisibility(
                visible = showScrollToTop,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            listState.animateScrollToItem(0)
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "回到顶部",
                    )
                }
            }
        },
    ) { innerPadding ->
        val detail = state.detail
        if (detail == null && state.isLoadingDetail) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        if (detail == null && state.detailError != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(state.detailError.orEmpty(), color = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = viewModel::loadDetail) { Text("重试") }
            }
            return@Scaffold
        }

        if (detail == null) return@Scaffold

        val descriptionBlocks = remember(detail.descr) { BbCodeParser.parse(detail.descr) }
        val descriptionImages = remember(descriptionBlocks) {
            descriptionBlocks.filterIsInstance<BbBlock.Image>().map { it.url }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Cover / Image carousel
            if (detail.imageList.isNotEmpty()) {
                item(key = "gallery") {
                    val pagerState = rememberPagerState(pageCount = { detail.imageList.size })
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            var coverBounds by remember(page) { mutableStateOf<Rect?>(null) }
                            AsyncImage(
                                model = detail.imageList[page],
                                contentDescription = "封面图 ${page + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onGloballyPositioned { coords ->
                                        val b = coords.boundsInRoot()
                                        coverBounds = b
                                        imageBoundsMap[detail.imageList[page]] = b
                                    }
                                    .clickable { openPreview(detail.imageList, page, coverBounds) },
                            )
                        }
                        if (detail.imageList.size > 1) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp),
                            ) {
                                Text(
                                    text = "${pagerState.currentPage + 1}/${detail.imageList.size}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Header metadata card
            item(key = "header") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = detail.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                if (detail.smallDescr.isNotBlank()) {
                                    Text(
                                        text = detail.smallDescr,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        // Badges
                        val remaining = remember(detail.discountEndTime) {
                            Formatters.formatRemainingTime(detail.discountEndTime)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (detail.discount.isHighlighted) {
                                val badgeColor = if (detail.discount.isFree) MTeamColors.FreeGreen else MTeamColors.PromoAmber
                                val label = if (remaining != null) "${detail.discount.label} · $remaining" else detail.discount.label
                                BadgePill(text = label, backgroundColor = badgeColor, textColor = Color.White)
                            }
                            detail.doubanRating?.let {
                                BadgePill(
                                    text = "豆瓣 $it",
                                    backgroundColor = MTeamColors.DoubanGreen.copy(alpha = 0.14f),
                                    textColor = MTeamColors.DoubanGreen,
                                    modifier = if (!detail.doubanUrl.isNullOrBlank()) {
                                        Modifier.clickable {
                                            runCatching { uriHandler.openUri(detail.doubanUrl) }
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                            }
                            detail.imdbRating?.let {
                                BadgePill(
                                    text = "IMDb $it",
                                    backgroundColor = MTeamColors.ImdbAmber.copy(alpha = 0.18f),
                                    textColor = Color(0xFFB45309),
                                    modifier = if (!detail.imdbUrl.isNullOrBlank()) {
                                        Modifier.clickable {
                                            runCatching { uriHandler.openUri(detail.imdbUrl) }
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                            }
                            detail.tags.forEach { tag ->
                                val c = Color(tag.colorHex)
                                BadgePill(text = tag.label, backgroundColor = c.copy(alpha = 0.14f), textColor = c)
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "大小 ${Formatters.formatBytes(detail.sizeBytes)}",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.ArrowUpward,
                                        contentDescription = "做种",
                                        tint = MTeamColors.SeederGreen,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "${detail.seeders}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MTeamColors.SeederGreen,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.ArrowDownward,
                                        contentDescription = "下载",
                                        tint = MTeamColors.LeecherAmber,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "${detail.leechers}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MTeamColors.LeecherAmber,
                                    )
                                }
                            }
                        }

                        detail.createdDate?.let { created ->
                            Text(
                                text = "发布时间：$created",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Action buttons row
            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { viewModel.downloadTorrentFile(context) },
                        enabled = !state.isDownloadingTorrent,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (state.isDownloadingTorrent) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("下载 .torrent")
                    }

                    FilledTonalButton(
                        onClick = viewModel::copyDownloadLink,
                        enabled = !state.isCopyingLink,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (state.isCopyingLink) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("复制链接")
                    }
                }
            }

            // Description header
            item(key = "description_header") {
                Text(
                    text = "种子简介",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }

            // Lazy description blocks so off-screen images don't saturate connections all at once
            when {
                state.isLoadingDetail && detail.descr.isBlank() -> {
                    item(key = "description_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                state.detailError != null && detail.descr.isBlank() -> {
                    item(key = "description_error") {
                        Text(
                            text = state.detailError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                descriptionBlocks.isEmpty() -> {
                    item(key = "description_empty") {
                        Text(
                            text = "暂无简介内容",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    itemsIndexed(
                        items = descriptionBlocks,
                        key = { index, _ -> "descr_block_$index" },
                    ) { _, block ->
                        BbBlockItem(
                            block = block,
                            allImages = descriptionImages,
                            onImageBoundsChanged = { url, bounds -> imageBoundsMap[url] = bounds },
                            onImageClick = { images, index, bounds ->
                                openPreview(images, index, bounds)
                            },
                        )
                    }
                }
            }

            // Comments header
            item(key = "comments_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "评论 (${state.commentsTotal})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    if (state.isLoadingComments) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                }
            }

            if (state.comments.isEmpty() && !state.isLoadingComments) {
                item(key = "comments_empty") {
                    Text(
                        text = "暂无评论",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.comments, key = { "comment_${it.id}" }) { comment ->
                    CommentCard(
                        comment = comment,
                        onImageClick = { images, index, bounds ->
                            openPreview(images, index, bounds)
                        },
                    )
                }
            }

            if (state.canLoadMoreComments) {
                item(key = "comments_more") {
                    OutlinedButton(
                        onClick = { viewModel.loadComments(state.commentsPage + 1) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("加载更多评论")
                    }
                }
            }
        }
    }

        if (previewImages.isNotEmpty()) {
            ImagePreviewOverlay(
                images = previewImages,
                initialIndex = previewIndex,
                sourceBounds = previewSourceBounds,
                boundsLookup = { url -> imageBoundsMap[url] },
                onDismiss = {
                    previewImages = emptyList()
                    previewSourceBounds = null
                },
            )
        }
    }
}

@Composable
private fun CommentCard(
    comment: TorrentComment,
    onImageClick: (images: List<String>, index: Int, sourceBounds: Rect?) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = comment.author,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = Formatters.formatRelativeTime(comment.createdDate),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BbCodeContent(
                rawText = comment.text,
                onImageClick = onImageClick,
            )
        }
    }
}
