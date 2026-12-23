package com.ningyvu.mteam.ui.screens.torrents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ningyvu.mteam.data.model.DiscountFilter
import com.ningyvu.mteam.data.model.TopSection
import com.ningyvu.mteam.data.model.TorrentItem
import com.ningyvu.mteam.ui.components.TorrentCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentListScreen(
    viewModel: TorrentListViewModel,
    showAdultCategory: Boolean,
    barsVisible: Boolean,
    scrollToTopTrigger: Int,
    onBarsVisibilityChange: (Boolean) -> Unit,
    onTorrentClick: (TorrentItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showDiscountMenu by remember { mutableStateOf(false) }

    val topSections = remember(showAdultCategory) {
        TopSection.entries.filter { showAdultCategory || !it.isAdult }
    }
    val selectedTabIndex = topSections.indexOf(state.selectedSection).coerceAtLeast(0)

    val level1Groups = remember(state.categoryTree, state.selectedSection) {
        state.categoryTree.level1GroupsFor(state.selectedSection)
    }
    val directChildren = remember(state.categoryTree, state.selectedSection) {
        state.categoryTree.directChildrenFor(state.selectedSection)
    }
    val level2Children = remember(state.categoryTree, state.selectedSection, state.selectedLevel1Id) {
        state.categoryTree.level2ChildrenFor(state.selectedSection, state.selectedLevel1Id)
    }
    val selectedLevel1Group = remember(level1Groups, state.selectedLevel1Id) {
        level1Groups.firstOrNull { it.id == state.selectedLevel1Id }
    }

    // Auto-hide top & bottom bars when scrolling down, restore when scrolling up or near top
    val currentBarsVisible by rememberUpdatedState(barsVisible)
    val currentCallback by rememberUpdatedState(onBarsVisibilityChange)
    val thresholdPx = with(LocalDensity.current) { 28.dp.toPx() }

    val nestedScrollConnection = remember(listState, thresholdPx) {
        object : NestedScrollConnection {
            private var accumulated = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy == 0f) return Offset.Zero

                // Reset accumulator on direction reversal
                if ((dy < 0f && accumulated > 0f) || (dy > 0f && accumulated < 0f)) {
                    accumulated = 0f
                }
                accumulated += dy

                if (accumulated < -thresholdPx && currentBarsVisible) {
                    // Only hide once user actually scrolled past the very top
                    if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 40) {
                        currentCallback(false)
                        accumulated = 0f
                    }
                } else if (accumulated > thresholdPx && !currentBarsVisible) {
                    currentCallback(true)
                    accumulated = 0f
                }
                return Offset.Zero
            }
        }
    }

    val isAtTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 16
        }
    }
    val showScrollToTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex >= 2
        }
    }

    fun scrollToTopSmoothly() {
        onBarsVisibilityChange(true)
        scope.launch {
            if (listState.firstVisibleItemIndex > 12) {
                listState.scrollToItem(8)
            }
            listState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            scrollToTopSmoothly()
        }
    }

    LaunchedEffect(isAtTop) {
        if (isAtTop && !barsVisible) {
            onBarsVisibilityChange(true)
        }
    }

    LaunchedEffect(showAdultCategory) {
        viewModel.ensureAdultVisibility(showAdultCategory)
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val totalItems = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 5
        }
    }

    LaunchedEffect(shouldLoadMore, state.canLoadMore) {
        if (shouldLoadMore && state.canLoadMore) {
            viewModel.loadNextPage()
        }
    }

    // Only apply statusBars inset here; bottom navigation padding is owned by HomeScaffold (no double bottom gap!)
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            AnimatedVisibility(
                visible = showScrollToTop,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                SmallFloatingActionButton(
                    onClick = { scrollToTopSmoothly() },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = if (!barsVisible) Modifier.navigationBarsPadding() else Modifier,
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "回到顶部",
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Collapsible top chrome (search + discount + 3-tier categories)
            AnimatedVisibility(
                visible = barsVisible,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Unified 44.dp height Search Bar + matching 44.dp Discount Dropdown
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "搜索",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (state.keyword.isEmpty()) {
                                        Text(
                                            text = if (viewModel.onlyFav) "搜索我的收藏..." else "搜索 M-Team 种子...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    BasicTextField(
                                        value = state.keyword,
                                        onValueChange = viewModel::onKeywordChange,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                keyboardController?.hide()
                                                viewModel.submitSearch()
                                            },
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (state.keyword.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            keyboardController?.hide()
                                            viewModel.clearSearch()
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "清除",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Exact same 44.dp height Discount Dropdown Button
                        val isDiscountActive = state.discountFilter != DiscountFilter.ALL
                        Box {
                            Surface(
                                modifier = Modifier
                                    .height(44.dp)
                                    .clickable { showDiscountMenu = true },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDiscountActive) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isDiscountActive) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                                    },
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FilterList,
                                        contentDescription = "优惠筛选",
                                        tint = if (isDiscountActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Text(
                                        text = if (isDiscountActive) state.discountFilter.label else "优惠",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (isDiscountActive) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (isDiscountActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = null,
                                        tint = if (isDiscountActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showDiscountMenu,
                                onDismissRequest = { showDiscountMenu = false },
                            ) {
                                DiscountFilter.entries.forEach { filter ->
                                    DropdownMenuItem(
                                        text = { Text(filter.label) },
                                        onClick = {
                                            showDiscountMenu = false
                                            viewModel.selectDiscount(filter)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Clear 3-tier category hierarchy (main Torrents tab)
                    if (!viewModel.onlyFav) {
                        // Tier 0 (Top Sections): 综合 / 电影 / 影剧 / 音乐 / 官组 / (成人)
                        ScrollableTabRow(
                            selectedTabIndex = selectedTabIndex,
                            edgePadding = 8.dp,
                            divider = {},
                        ) {
                            topSections.forEach { section ->
                                Tab(
                                    selected = state.selectedSection == section,
                                    onClick = { viewModel.selectTopSection(section) },
                                    text = { Text(section.label) },
                                )
                            }
                        }

                        // Tier 1: Level-1 parent categories (for 综合 / 成人)
                        AnimatedVisibility(visible = level1Groups.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                item(key = "l1_all_${state.selectedSection.id}") {
                                    FilterChip(
                                        selected = state.selectedLevel1Id == null,
                                        onClick = { viewModel.selectLevel1Group(null) },
                                        label = { Text("全部${state.selectedSection.label}") },
                                    )
                                }
                                items(level1Groups, key = { "l1_${it.id}" }) { group ->
                                    FilterChip(
                                        selected = state.selectedLevel1Id == group.id,
                                        onClick = { viewModel.selectLevel1Group(group.id) },
                                        label = { Text(group.name) },
                                    )
                                }
                            }
                        }

                        // Direct children (for 电影 / 影剧 / 音乐)
                        AnimatedVisibility(visible = directChildren.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                item(key = "direct_all_${state.selectedSection.id}") {
                                    FilterChip(
                                        selected = state.selectedLevel2Id == null,
                                        onClick = { viewModel.selectLevel2Sub(null) },
                                        label = { Text("全部${state.selectedSection.label}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                    )
                                }
                                items(directChildren, key = { "direct_${it.id}" }) { sub ->
                                    FilterChip(
                                        selected = state.selectedLevel2Id == sub.id,
                                        onClick = { viewModel.selectLevel2Sub(sub.id) },
                                        label = { Text(sub.name) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                    )
                                }
                            }
                        }

                        // Tier 2: Level-2 leaf categories under the selected Level-1 parent group
                        AnimatedVisibility(visible = level2Children.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                item(key = "l2_all_${state.selectedLevel1Id}") {
                                    FilterChip(
                                        selected = state.selectedLevel2Id == null,
                                        onClick = { viewModel.selectLevel2Sub(null) },
                                        label = {
                                            Text(
                                                text = "全部${selectedLevel1Group?.name.orEmpty()}",
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                    )
                                }
                                items(level2Children, key = { "l2_${it.id}" }) { sub ->
                                    FilterChip(
                                        selected = state.selectedLevel2Id == sub.id,
                                        onClick = { viewModel.selectLevel2Sub(sub.id) },
                                        label = {
                                            Text(
                                                text = sub.name,
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Content area
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .weight(1f)
                    .nestedScroll(nestedScrollConnection),
            ) {
                when {
                    state.isLoading && state.items.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    state.error != null && state.items.isEmpty() -> {
                        ErrorStateView(
                            message = state.error.orEmpty(),
                            onRetry = { viewModel.loadFirstPage() },
                        )
                    }

                    state.hasLoadedOnce && state.items.isEmpty() -> {
                        EmptyStateView(
                            message = if (viewModel.onlyFav) "还没有收藏的种子" else "没有找到匹配的种子",
                            onRefresh = viewModel::refresh,
                        )
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.items, key = { it.id }) { item ->
                                TorrentCard(
                                    item = item,
                                    categoryName = item.categoryId?.let { state.categoryTree.nameById[it] },
                                    onClick = { onTorrentClick(item) },
                                    onToggleFavorite = { viewModel.toggleFavorite(item) },
                                )
                            }

                            item(key = "footer") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (!barsVisible) Modifier.navigationBarsPadding() else Modifier)
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        state.isLoadingMore -> {
                                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                        }
                                        state.pageNumber >= state.totalPages -> {
                                            Text(
                                                text = "共 ${state.total} 条结果，已加载全部",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        else -> {
                                            Spacer(modifier = Modifier.height(8.dp))
                                        }
                                    }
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
private fun ErrorStateView(
    message: String,
    onRetry: () -> Unit,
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
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onRetry) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("重试")
            }
        }
    }
}

@Composable
private fun EmptyStateView(
    message: String,
    onRefresh: () -> Unit,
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
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(onClick = onRefresh) {
            Text("刷新")
        }
    }
}
