package com.ningyvu.mteam.ui.screens.cards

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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ningyvu.mteam.data.model.CardAlbumEntry
import com.ningyvu.mteam.data.model.CardMarketListing
import com.ningyvu.mteam.data.model.CardMarketOrder
import com.ningyvu.mteam.data.model.CardRarity
import com.ningyvu.mteam.data.model.CardStack
import com.ningyvu.mteam.data.model.MechanismCardItem
import com.ningyvu.mteam.data.model.PtCardItem
import com.ningyvu.mteam.ui.components.BadgePill
import com.ningyvu.mteam.ui.theme.MTeamColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardsScreen(
    viewModel: CardsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedStackForAction by remember { mutableStateOf<CardStack?>(null) }
    var confirmBatchDecompose by remember { mutableStateOf(false) }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    // Drawn pack result modal
    state.lastDrawnCards?.let { drawn ->
        PackResultDialog(
            cards = drawn,
            onDismiss = viewModel::dismissPackResult,
        )
    }

    // Card action dialog (decompose / sell)
    selectedStackForAction?.let { stack ->
        CardActionDialog(
            stack = stack,
            decomposeValue = state.config.decomposeValue[stack.representative.rarity],
            isBusy = state.isBusyAction,
            onDecompose = {
                viewModel.decomposeSingleCard(stack.representative)
                selectedStackForAction = null
            },
            onSell = { price ->
                viewModel.sellCard(stack.representative, price)
                selectedStackForAction = null
            },
            onDismiss = { selectedStackForAction = null },
        )
    }

    // Market orderbook & buy dialog
    state.selectedMarketListing?.let { listing ->
        MarketOrderbookDialog(
            listing = listing,
            orderbook = state.selectedOrderbook,
            isLoading = state.isLoadingOrderbook,
            isBusy = state.isBusyAction,
            onBuy = { price, orderId -> viewModel.buyFromMarket(listing, price, orderId) },
            onDismiss = viewModel::closeOrderbook,
        )
    }

    if (confirmBatchDecompose) {
        AlertDialog(
            onDismissRequest = { confirmBatchDecompose = false },
            title = { Text("一键分解多余 N / R 卡？") },
            text = { Text("将保留每种 N / R 卡片至少 1 张（不影响卡册收集），仅分解多出的重复副本换取灰烬。") },
            confirmButton = {
                Button(onClick = {
                    confirmBatchDecompose = false
                    viewModel.decomposeDuplicateLowRarity()
                }) { Text("确认分解") }
            },
            dismissButton = {
                TextButton(onClick = { confirmBatchDecompose = false }) { Text("取消") }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                title = { Text("集卡") },
                actions = {
                    // Gem / Ash balance pill
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalFireDepartment,
                                contentDescription = "灰烬",
                                tint = MTeamColors.PromoAmber,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = state.gemBalance?.let { formatNumber(it) } ?: "--",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    IconButton(onClick = viewModel::refreshAll, enabled = !state.isRefreshingHeader) {
                        if (state.isRefreshingHeader) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Compact summary strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniStatChip("总卡", state.summary.totalCards.toString(), Modifier.weight(1f))
                MiniStatChip("薪王", state.summary.xinwang.toString(), Modifier.weight(1f))
                MiniStatChip("完册", state.summary.completedAlbums.toString(), Modifier.weight(1f))
                MiniStatChip("守火", state.summary.guardingFlames.toString(), Modifier.weight(1f))
            }

            // 4 sub-tabs
            TabRow(selectedTabIndex = state.activeTab.ordinal) {
                CardsSubTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(tab.label) },
                    )
                }
            }

            when (state.activeTab) {
                CardsSubTab.FORGE -> ForgeTabContent(
                    state = state,
                    onOpenPack = viewModel::openPack,
                    onUseMechanism = viewModel::useMechanism,
                )
                CardsSubTab.INVENTORY -> InventoryTabContent(
                    state = state,
                    onKeywordChange = viewModel::onInventoryKeywordChange,
                    onSearch = viewModel::loadInventory,
                    onSelectRarity = viewModel::selectInventoryRarity,
                    onBatchDecompose = { confirmBatchDecompose = true },
                    onCardClick = { selectedStackForAction = it },
                )
                CardsSubTab.ALBUM -> AlbumTabContent(
                    state = state,
                    onRefresh = viewModel::loadAlbum,
                    onRedeem = viewModel::redeemAlbum,
                )
                CardsSubTab.MARKET -> MarketTabContent(
                    state = state,
                    onToggleMyOrders = viewModel::toggleMarketOrdersView,
                    onKeywordChange = viewModel::onMarketKeywordChange,
                    onSearch = viewModel::loadMarket,
                    onSelectRarity = viewModel::selectMarketRarity,
                    onListingClick = viewModel::openOrderbook,
                    onCancelOrder = viewModel::cancelOrder,
                )
            }
        }
    }
}

@Composable
private fun MiniStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun ForgeTabContent(
    state: CardsUiState,
    onOpenPack: (Int) -> Unit,
    onUseMechanism: (MechanismCardItem) -> Unit,
) {
    val packCost = state.config.packCost
    val tenCost = packCost * 10
    val balance = state.gemBalance

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Pack Opening Card
        item(key = "pack_card") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MTeamColors.PromoAmber,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "灰烬工坊 · 锻造抽卡",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }

                    Text(
                        text = "消耗灰烬锻造电影卡片（N / R / SR / SSR / UR），集齐单部影片全部 5 种稀有度可在「卡册」领取丰厚灰烬奖励。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "单抽消耗：$packCost 灰烬",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = "当前余额：${balance?.let { formatNumber(it) } ?: "--"} 灰烬",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { onOpenPack(1) },
                            enabled = !state.isOpeningPack && (balance == null || balance >= packCost),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (state.isOpeningPack) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("单抽 ×1 ($packCost)")
                            }
                        }

                        Button(
                            onClick = { onOpenPack(10) },
                            enabled = !state.isOpeningPack && (balance == null || balance >= tenCost),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (state.isOpeningPack) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text("十连 ×10 ($tenCost)")
                            }
                        }
                    }

                    // Decompose reference strip
                    val dec = state.config.decomposeValue
                    Text(
                        text = "分解参考：N=${dec[CardRarity.N] ?: 8} · R=${dec[CardRarity.R] ?: 15} · SR=${dec[CardRarity.SR] ?: 50} · SSR=${dec[CardRarity.SSR] ?: 150} 灰烬",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Mechanism cards section
        item(key = "mech_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "我的道具卡 (${state.mechanisms.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                if (state.isLoadingMechanisms) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }
        }

        if (state.mechanisms.isEmpty() && !state.isLoadingMechanisms) {
            item(key = "mech_empty") {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = "暂无未使用的道具卡（魔力兑换券 / 单种免费卡 / 7天 VIP 卡）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                }
            }
        } else {
            items(state.mechanisms, key = { "mech_${it.id}" }) { mech ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                BadgePill(
                                    text = mech.rarity.code,
                                    backgroundColor = Color(mech.rarity.colorHex),
                                    textColor = Color.White,
                                )
                                Text(
                                    text = mech.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = mech.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (mech.isUsableDirectly) {
                            FilledTonalButton(
                                onClick = { onUseMechanism(mech) },
                                enabled = !state.isBusyAction,
                            ) {
                                Text("使用")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InventoryTabContent(
    state: CardsUiState,
    onKeywordChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectRarity: (CardRarity?) -> Unit,
    onBatchDecompose: () -> Unit,
    onCardClick: (CardStack) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.inventoryKeyword,
                onValueChange = onKeywordChange,
                placeholder = { Text("搜索影片名...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    onSearch()
                }),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onBatchDecompose,
                enabled = !state.isBusyAction && state.inventoryStacks.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
            ) {
                Text("分解重复", fontSize = 12.sp)
            }
        }

        // Rarity filter row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                FilterChip(
                    selected = state.inventoryRarityFilter == null,
                    onClick = { onSelectRarity(null) },
                    label = { Text("全部 (${state.inventoryTotal})") },
                )
            }
            items(CardRarity.entries) { rarity ->
                FilterChip(
                    selected = state.inventoryRarityFilter == rarity,
                    onClick = { onSelectRarity(rarity) },
                    label = { Text(rarity.code) },
                )
            }
        }

        when {
            state.isLoadingInventory && state.inventoryStacks.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.inventoryError != null && state.inventoryStacks.isEmpty() -> {
                CenteredMessageWithRetry(state.inventoryError, onSearch)
            }
            state.inventoryStacks.isEmpty() -> {
                CenteredMessageWithRetry("背包里还没有卡片，去「工坊」抽几包吧！", onSearch)
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.inventoryStacks, key = { it.key }) { stack ->
                        PtCardGridTile(
                            card = stack.representative,
                            count = stack.count,
                            onClick = { onCardClick(stack) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PtCardGridTile(
    card: PtCardItem,
    count: Int,
    onClick: () -> Unit,
) {
    val rarityColor = Color(card.rarity.colorHex)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, rarityColor.copy(alpha = 0.7f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.74f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                rarityColor.copy(alpha = 0.28f),
                                MaterialTheme.colorScheme.surfaceVariant,
                            )
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (card.poster != null) {
                    AsyncImage(
                        model = card.poster,
                        contentDescription = card.filmName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Icon(
                            Icons.Default.Style,
                            contentDescription = null,
                            tint = rarityColor,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = card.filmName,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Rarity badge (top-left)
                BadgePill(
                    text = card.rarity.code,
                    backgroundColor = rarityColor,
                    textColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )

                // Stack count badge (top-right)
                if (count > 1) {
                    BadgePill(
                        text = "×$count",
                        backgroundColor = Color.Black.copy(alpha = 0.72f),
                        textColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    )
                }

                // Title badge (bottom-left)
                BadgePill(
                    text = "${card.title} · ${card.provenanceLabel}",
                    backgroundColor = Color.Black.copy(alpha = 0.65f),
                    textColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                )
            }

            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                Text(
                    text = card.filmName,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (card.year.isNotBlank()) {
                    Text(
                        text = card.year,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumTabContent(
    state: CardsUiState,
    onRefresh: () -> Unit,
    onRedeem: (CardAlbumEntry) -> Unit,
) {
    when {
        state.isLoadingAlbum && state.albumEntries.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.albumError != null && state.albumEntries.isEmpty() -> {
            CenteredMessageWithRetry(state.albumError, onRefresh)
        }
        state.albumEntries.isEmpty() -> {
            CenteredMessageWithRetry("卡册图鉴还是空的，快去抽卡或逛市场收集吧！", onRefresh)
        }
        else -> {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.albumEntries, key = { "album_${it.filmId}" }) { entry ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 52.dp, height = 72.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (entry.poster != null) {
                                    AsyncImage(
                                        model = entry.poster,
                                        contentDescription = entry.filmName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Default.Style, contentDescription = null, modifier = Modifier.size(22.dp))
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = entry.filmName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${entry.collectedRarityCount}/5",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (entry.isComplete) MTeamColors.FreeGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                // 5 rarity slots
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    CardRarity.ascendingOrder.forEach { r ->
                                        val slot = entry.slots[r]
                                        val c = Color(r.colorHex)
                                        BadgePill(
                                            text = if (slot != null && slot.count > 1) "${r.code}×${slot.count}" else r.code,
                                            backgroundColor = if (slot != null) c else MaterialTheme.colorScheme.surfaceVariant,
                                            textColor = if (slot != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        )
                                    }
                                }

                                if (entry.isComplete) {
                                    Button(
                                        onClick = { onRedeem(entry) },
                                        enabled = !state.isBusyAction,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp),
                                    ) {
                                        Text("集齐 5 稀有度 · 领取灰烬奖励", fontSize = 12.sp)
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
private fun MarketTabContent(
    state: CardsUiState,
    onToggleMyOrders: (Boolean) -> Unit,
    onKeywordChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectRarity: (CardRarity?) -> Unit,
    onListingClick: (CardMarketListing) -> Unit,
    onCancelOrder: (CardMarketOrder) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Sub-mode switcher + market stats
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = !state.showMyOrders,
                onClick = { onToggleMyOrders(false) },
                label = { Text("市场行情") },
            )
            FilterChip(
                selected = state.showMyOrders,
                onClick = { onToggleMyOrders(true) },
                label = { Text("我的挂单 (${state.myOrders.size})") },
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "24h量 ${state.marketStats.vol24h} · 挂单 ${state.marketStats.openOrders}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.showMyOrders) {
            when {
                state.isLoadingMyOrders && state.myOrders.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.myOrders.isEmpty() -> {
                    CenteredMessageWithRetry("当前没有进行中的挂单", { onToggleMyOrders(true) })
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.myOrders, key = { "order_${it.orderId}" }) { order ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            BadgePill(
                                                text = if (order.side == "buy") "买单" else "卖单",
                                                backgroundColor = if (order.side == "buy") MTeamColors.FreeGreen else MTeamColors.PromoAmber,
                                                textColor = Color.White,
                                            )
                                            BadgePill(
                                                text = order.rarity.code,
                                                backgroundColor = Color(order.rarity.colorHex),
                                                textColor = Color.White,
                                            )
                                            Text(
                                                text = order.filmName,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = "价格：${formatNumber(order.price)} 灰烬",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    TextButton(
                                        onClick = { onCancelOrder(order) },
                                        enabled = !state.isBusyAction,
                                    ) {
                                        Text("撤单", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = state.marketKeyword,
                onValueChange = onKeywordChange,
                placeholder = { Text("搜索市场卡片...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    onSearch()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.marketRarityFilter == null,
                        onClick = { onSelectRarity(null) },
                        label = { Text("全部") },
                    )
                }
                items(CardRarity.entries) { r ->
                    FilterChip(
                        selected = state.marketRarityFilter == r,
                        onClick = { onSelectRarity(r) },
                        label = { Text(r.code) },
                    )
                }
            }

            when {
                state.isLoadingMarket && state.marketListings.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.marketError != null && state.marketListings.isEmpty() -> {
                    CenteredMessageWithRetry(state.marketError, onSearch)
                }
                state.marketListings.isEmpty() -> {
                    CenteredMessageWithRetry("暂无匹配的卡片市场挂单", onSearch)
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            state.marketListings,
                            key = { "${it.filmId}_${it.rarity.code}_${it.provenance}" },
                        ) { listing ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onListingClick(listing) },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            BadgePill(
                                                text = listing.rarity.code,
                                                backgroundColor = Color(listing.rarity.colorHex),
                                                textColor = Color.White,
                                            )
                                            Text(
                                                text = listing.filmName,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = "24h成交 ${listing.vol24h} · 最高买价 ${listing.highestBid?.let { formatNumber(it) } ?: "--"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = listing.lowestAsk?.let { "${formatNumber(it)} 灰烬" } ?: "暂无卖单",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (listing.lowestAsk != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "点击查看盘口",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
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
private fun PackResultDialog(
    cards: List<PtCardItem>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("开包结果（共 ${cards.size} 张）", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(cards, key = { "draw_${it.id}_${it.serial}" }) { card ->
                    val c = Color(card.rarity.colorHex)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, c.copy(alpha = 0.7f)),
                        color = c.copy(alpha = 0.08f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BadgePill(text = card.rarity.code, backgroundColor = c, textColor = Color.White)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.filmName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${card.title} · ${card.provenanceLabel}${card.serial?.let { " · #$it" } ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("收入背包") }
        },
    )
}

@Composable
private fun CardActionDialog(
    stack: CardStack,
    decomposeValue: Long?,
    isBusy: Boolean,
    onDecompose: () -> Unit,
    onSell: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val card = stack.representative
    var priceInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BadgePill(text = card.rarity.code, backgroundColor = Color(card.rarity.colorHex), textColor = Color.White)
                Text(card.filmName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "持有数量：${stack.count} 张\n称号：${card.title} · 来源：${card.provenanceLabel}" +
                        (card.serial?.let { "\n编号：#$it" } ?: "") +
                        (card.tradeLockUntil?.let { "\n交易锁定至：$it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                )

                HorizontalDivider()

                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { priceInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("市场挂卖净价（灰烬）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (decomposeValue != null) {
                        OutlinedButton(
                            onClick = onDecompose,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("分解 (+$decomposeValue)")
                        }
                    }
                    Button(
                        onClick = { priceInput.toLongOrNull()?.let { onSell(it) } },
                        enabled = !isBusy && (priceInput.toLongOrNull() ?: 0L) > 0L,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("挂单出售")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
private fun MarketOrderbookDialog(
    listing: CardMarketListing,
    orderbook: com.ningyvu.mteam.data.model.CardOrderbook?,
    isLoading: Boolean,
    isBusy: Boolean,
    onBuy: (price: Long, orderId: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BadgePill(text = listing.rarity.code, backgroundColor = Color(listing.rarity.colorHex), textColor = Color.White)
                Text(listing.filmName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                orderbook == null || (orderbook.asks.isEmpty() && orderbook.bids.isEmpty()) -> {
                    Text("当前暂无盘口深度数据", style = MaterialTheme.typography.bodySmall)
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("卖盘 (Asks)", style = MaterialTheme.typography.labelLarge, color = MTeamColors.LeecherAmber)
                        if (orderbook.asks.isEmpty()) {
                            Text("暂无卖单", style = MaterialTheme.typography.bodySmall)
                        } else {
                            orderbook.asks.take(5).forEach { ask ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${formatNumber(ask.price)} 灰烬 × ${ask.qty}", style = MaterialTheme.typography.bodySmall)
                                    FilledTonalButton(
                                        onClick = { onBuy(ask.price, ask.orderId) },
                                        enabled = !isBusy,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp),
                                    ) {
                                        Text("买入", fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        Text("买盘 (Bids)", style = MaterialTheme.typography.labelLarge, color = MTeamColors.SeederGreen)
                        if (orderbook.bids.isEmpty()) {
                            Text("暂无买单", style = MaterialTheme.typography.bodySmall)
                        } else {
                            orderbook.bids.take(5).forEach { bid ->
                                Text(
                                    text = "${formatNumber(bid.price)} 灰烬 × ${bid.qty}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
private fun CenteredMessageWithRetry(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = onRetry) { Text("刷新") }
    }
}

private fun formatNumber(value: Long): String = String.format(Locale.US, "%,d", value)
