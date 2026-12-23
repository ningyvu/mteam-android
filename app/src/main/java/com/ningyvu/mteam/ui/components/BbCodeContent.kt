package com.ningyvu.mteam.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.ningyvu.mteam.util.BbBlock
import com.ningyvu.mteam.util.BbCodeParser

@Composable
fun BbCodeContent(
    rawText: String,
    onImageClick: (images: List<String>, index: Int, sourceBounds: Rect?) -> Unit,
    onImageBoundsChanged: (url: String, bounds: Rect) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val blocks = remember(rawText) { BbCodeParser.parse(rawText) }
    val allImages = remember(blocks) { blocks.filterIsInstance<BbBlock.Image>().map { it.url } }

    if (blocks.isEmpty()) {
        Text(
            text = "暂无简介内容",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        blocks.forEach { block ->
            BbBlockItem(
                block = block,
                allImages = allImages,
                onImageClick = onImageClick,
                onImageBoundsChanged = onImageBoundsChanged,
            )
        }
    }
}

@Composable
fun BbBlockItem(
    block: BbBlock,
    allImages: List<String>,
    onImageClick: (images: List<String>, index: Int, sourceBounds: Rect?) -> Unit,
    onImageBoundsChanged: (url: String, bounds: Rect) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val quoteBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)

    when (block) {
        is BbBlock.Text -> {
            val annotated = remember(block, linkColor) {
                buildAnnotatedString {
                    append(block.text)
                    block.links.forEach { link ->
                        addLink(
                            url = LinkAnnotation.Url(
                                url = link.url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                ),
                            ),
                            start = link.start,
                            end = link.end,
                        )
                    }
                }
            }
            SelectionContainer {
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 22.sp,
                    ),
                    modifier = modifier,
                )
            }
        }

        is BbBlock.Image -> {
            val imgIndex = remember(allImages, block.url) {
                allImages.indexOf(block.url).coerceAtLeast(0)
            }
            RetryableInlineImage(
                url = block.url,
                onBoundsChanged = { bounds -> onImageBoundsChanged(block.url, bounds) },
                onClick = { bounds -> onImageClick(allImages, imgIndex, bounds) },
                modifier = modifier,
            )
        }

        is BbBlock.Quote -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(8.dp),
                modifier = modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawLine(
                            color = quoteBorderColor,
                            start = Offset(0f, 8.dp.toPx()),
                            end = Offset(0f, size.height - 8.dp.toPx()),
                            strokeWidth = 3.dp.toPx(),
                        )
                    },
            ) {
                SelectionContainer {
                    Text(
                        text = block.text,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 14.dp, top = 10.dp, end = 12.dp, bottom = 10.dp),
                    )
                }
            }
        }

        is BbBlock.Code -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = block.text,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RetryableInlineImage(
    url: String,
    onBoundsChanged: (Rect) -> Unit,
    onClick: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var retryNonce by remember(url) { mutableIntStateOf(0) }
    var imageBounds by remember(url) { mutableStateOf<Rect?>(null) }

    val imageRequest = remember(url, retryNonce) {
        ImageRequest.Builder(context)
            .data(url)
            .setParameter("retry", retryNonce, memoryCacheKey = null)
            // Software bitmap avoids silent blank draws on ultra-tall PT screenshot contact sheets
            .allowHardware(false)
            .precision(Precision.INEXACT)
            .crossfade(true)
            .build()
    }

    SubcomposeAsyncImage(
        model = imageRequest,
        contentDescription = "详情图片",
        contentScale = ContentScale.FillWidth,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                imageBounds = bounds
                onBoundsChanged(bounds)
            }
            .clickable { onClick(imageBounds) },
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        },
        error = { errState ->
            val reason = errState.result.throwable.message?.take(60)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp)
                    .clickable { retryNonce++ }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "图片加载失败，点击重试",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (!reason.isNullOrBlank()) {
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
    )
}
