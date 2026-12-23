package com.ningyvu.mteam.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ningyvu.mteam.data.model.DiscountType
import com.ningyvu.mteam.data.model.DownloadStatus
import com.ningyvu.mteam.data.model.TorrentItem
import com.ningyvu.mteam.ui.theme.MTeamColors
import com.ningyvu.mteam.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TorrentCard(
    item: TorrentItem,
    categoryName: String? = null,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val remaining = remember(item.discountEndTime) {
        Formatters.formatRemainingTime(item.discountEndTime)
    }
    val relativeTime = remember(item.createdDate) {
        Formatters.formatRelativeTime(item.createdDate)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                // Cover thumbnail
                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 98.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.coverUrl != null) {
                        AsyncImage(
                            model = item.coverUrl,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    if (item.isTop) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MTeamColors.TopRed.copy(alpha = 0.9f))
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "置顶",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = if (item.isCollected) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (item.isCollected) "取消收藏" else "收藏",
                                tint = if (item.isCollected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    if (item.smallDescr.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.smallDescr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Badges: category, discount, download status, ratings, tags
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!categoryName.isNullOrBlank()) {
                            BadgePill(
                                text = categoryName,
                                backgroundColor = MaterialTheme.colorScheme.secondaryContainer,
                                textColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }

                        if (item.discount.isHighlighted) {
                            val badgeColor = if (item.discount.isFree) MTeamColors.FreeGreen else MTeamColors.PromoAmber
                            val discountText = if (remaining != null) {
                                "${item.discount.label} · $remaining"
                            } else {
                                item.discount.label
                            }
                            BadgePill(text = discountText, backgroundColor = badgeColor, textColor = Color.White)
                        }

                        when (item.downloadStatus) {
                            DownloadStatus.COMPLETED -> {
                                StatusPill(
                                    icon = Icons.Default.CheckCircle,
                                    text = "已完成",
                                    color = MTeamColors.SeederGreen,
                                )
                            }
                            DownloadStatus.DOWNLOADING -> {
                                StatusPill(
                                    icon = Icons.Default.Downloading,
                                    text = "下载中",
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            DownloadStatus.NONE -> Unit
                        }

                        item.doubanRating?.let {
                            BadgePill(
                                text = "豆 $it",
                                backgroundColor = MTeamColors.DoubanGreen.copy(alpha = 0.14f),
                                textColor = MTeamColors.DoubanGreen,
                            )
                        }
                        item.imdbRating?.let {
                            BadgePill(
                                text = "IMDb $it",
                                backgroundColor = MTeamColors.ImdbAmber.copy(alpha = 0.18f),
                                textColor = Color(0xFFB45309),
                            )
                        }

                        item.tags.take(5).forEach { tag ->
                            val c = Color(tag.colorHex)
                            BadgePill(
                                text = tag.label,
                                backgroundColor = c.copy(alpha = 0.14f),
                                textColor = c,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Footer stats row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = Formatters.formatBytes(item.sizeBytes),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "做种",
                            tint = MTeamColors.SeederGreen,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = item.seeders.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MTeamColors.SeederGreen,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "下载",
                            tint = MTeamColors.LeecherAmber,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = item.leechers.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MTeamColors.LeecherAmber,
                        )
                    }
                    if (item.comments > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.ChatBubbleOutline,
                                contentDescription = "评论",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = item.comments.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (relativeTime.isNotBlank()) {
                    Text(
                        text = relativeTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun BadgePill(
    text: String,
    backgroundColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = backgroundColor,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun StatusPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: Color,
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(11.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = text,
                color = color,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
