package com.ningyvu.mteam.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun ImagePreviewOverlay(
    images: List<String>,
    initialIndex: Int,
    sourceBounds: Rect?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    val safeStart = initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { images.size })
    val scope = rememberCoroutineScope()

    // 0f = collapsed at sourceBounds, 1f = full-screen open
    val openProgress = remember { Animatable(0f) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var isDismissing by remember { mutableStateOf(false) }
    var dragAlphaFactor by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(Unit) {
        openProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        )
    }

    fun triggerAnimatedDismiss(flyOutDirectionY: Float = 0f) {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            if (flyOutDirectionY != 0f) {
                openProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                )
            } else {
                openProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
            }
            onDismiss()
        }
    }

    BackHandler(enabled = !isDismissing) {
        triggerAnimatedDismiss()
    }

    // Shared-element transform computed from sourceBounds -> full-screen overlaySize
    val useSharedBounds = sourceBounds != null &&
        overlaySize.width > 0 &&
        overlaySize.height > 0 &&
        pagerState.currentPage == safeStart

    val progress = openProgress.value
    val startScale = if (useSharedBounds && sourceBounds != null) {
        val sx = sourceBounds.width / overlaySize.width.toFloat()
        val sy = sourceBounds.height / overlaySize.height.toFloat()
        maxOf(sx, sy).coerceIn(0.18f, 1f)
    } else {
        0.88f
    }
    val startTx = if (useSharedBounds && sourceBounds != null) {
        sourceBounds.center.x - overlaySize.width / 2f
    } else {
        0f
    }
    val startTy = if (useSharedBounds && sourceBounds != null) {
        sourceBounds.center.y - overlaySize.height / 2f
    } else {
        0f
    }

    val heroScale = startScale + (1f - startScale) * progress
    val heroTx = startTx * (1f - progress)
    val heroTy = startTy * (1f - progress)
    val scrimAlpha = (0.96f * progress * dragAlphaFactor).coerceIn(0f, 0.96f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { overlaySize = it }
            .background(Color.Black.copy(alpha = scrimAlpha)),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = heroScale
                    scaleY = heroScale
                    translationX = heroTx
                    translationY = heroTy
                    alpha = if (useSharedBounds) {
                        (progress * 3f).coerceIn(0f, 1f)
                    } else {
                        progress
                    }
                },
        ) { page ->
            ZoomableDismissibleImagePage(
                imageUrl = images[page],
                isCurrentPage = pagerState.currentPage == page,
                onSingleTap = { triggerAnimatedDismiss() },
                onVerticalDragProgress = { factor -> dragAlphaFactor = factor },
                onVerticalDismiss = { dirY -> triggerAnimatedDismiss(dirY) },
            )
        }

        // Top bar: always shows current/total counter + close button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .graphicsLayer { alpha = (progress * dragAlphaFactor).coerceIn(0f, 1f) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }

            IconButton(
                onClick = { triggerAnimatedDismiss() },
                modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "关闭",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun ZoomableDismissibleImagePage(
    imageUrl: String,
    isCurrentPage: Boolean,
    onSingleTap: () -> Unit,
    onVerticalDragProgress: (Float) -> Unit,
    onVerticalDismiss: (Float) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val touchSlopPx = with(density) { 8.dp.toPx() }

    val scaleAnim = remember { Animatable(1f) }
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val dismissOffsetY = remember { Animatable(0f) }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var retryNonce by remember(imageUrl) { mutableIntStateOf(0) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            if (scaleAnim.value != 1f) scaleAnim.snapTo(1f)
            if (offsetAnim.value != Offset.Zero) offsetAnim.snapTo(Offset.Zero)
            if (dismissOffsetY.value != 0f) dismissOffsetY.snapTo(0f)
        }
    }

    fun clampOffset(raw: Offset, scale: Float): Offset {
        if (scale <= 1f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = (containerSize.width * (scale - 1f)) / 2f
        val maxY = (containerSize.height * (scale - 1f)) / 2f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY),
        )
    }

    val imageRequest = remember(imageUrl, retryNonce) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .setParameter("retry", retryNonce, memoryCacheKey = null)
            .allowHardware(false)
            .crossfade(true)
            .build()
    }

    val screenHeight = containerSize.height.coerceAtLeast(1).toFloat()
    val currentDragY = dismissOffsetY.value
    val dragDismissScale = (1f - (abs(currentDragY) / (screenHeight * 1.4f))).coerceIn(0.68f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { tapOffset ->
                        scope.launch {
                            val animSpecFloat = tween<Float>(durationMillis = 260, easing = FastOutSlowInEasing)
                            val animSpecOffset = tween<Offset>(durationMillis = 260, easing = FastOutSlowInEasing)

                            if (scaleAnim.value > 1.2f) {
                                coroutineScope {
                                    launch { scaleAnim.animateTo(1f, animSpecFloat) }
                                    launch { offsetAnim.animateTo(Offset.Zero, animSpecOffset) }
                                }
                            } else {
                                val targetScale = 2.6f
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val rawTargetOffset = (center - tapOffset) * (targetScale - 1f)
                                val clamped = clampOffset(rawTargetOffset, targetScale)
                                coroutineScope {
                                    launch { scaleAnim.animateTo(targetScale, animSpecFloat) }
                                    launch { offsetAnim.animateTo(clamped, animSpecOffset) }
                                }
                            }
                        }
                    },
                )
            }
            .pointerInput(dismissThresholdPx, touchSlopPx) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var verticalDismissLocked = false
                    var horizontalSwipeLocked = false
                    var totalDx = 0f
                    var totalDy = 0f

                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        val isZooming = pointerCount >= 2 || abs(zoomChange - 1f) > 0.005f
                        val isZoomed = scaleAnim.value > 1.02f

                        if (isZooming || isZoomed) {
                            // Reset any vertical dismiss drag if user pinches
                            if (verticalDismissLocked) {
                                verticalDismissLocked = false
                                scope.launch { dismissOffsetY.snapTo(0f) }
                                onVerticalDragProgress(1f)
                            }
                            val prevScale = scaleAnim.value
                            val nextScale = (prevScale * zoomChange).coerceIn(1f, 4.5f)
                            val nextOffset = if (nextScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val zoomDelta = if (prevScale > 0f) nextScale / prevScale else 1f
                                val adjusted = if (centroid != Offset.Unspecified && isZooming) {
                                    val fromCenter = centroid - center
                                    (offsetAnim.value - fromCenter) * zoomDelta + fromCenter + panChange
                                } else {
                                    offsetAnim.value + panChange
                                }
                                clampOffset(adjusted, nextScale)
                            }
                            scope.launch {
                                scaleAnim.snapTo(nextScale)
                                offsetAnim.snapTo(nextOffset)
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        } else if (pointerCount == 1 && panChange != Offset.Zero) {
                            totalDx += panChange.x
                            totalDy += panChange.y

                            if (!verticalDismissLocked && !horizontalSwipeLocked) {
                                if (abs(totalDy) > touchSlopPx && abs(totalDy) > abs(totalDx) * 1.2f) {
                                    verticalDismissLocked = true
                                } else if (abs(totalDx) > touchSlopPx && abs(totalDx) > abs(totalDy)) {
                                    horizontalSwipeLocked = true
                                }
                            }

                            if (verticalDismissLocked) {
                                val nextY = dismissOffsetY.value + panChange.y
                                val height = containerSize.height.coerceAtLeast(1).toFloat()
                                val factor = (1f - abs(nextY) / (height * 0.45f)).coerceIn(0.15f, 1f)
                                scope.launch { dismissOffsetY.snapTo(nextY) }
                                onVerticalDragProgress(factor)
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (verticalDismissLocked) {
                        val finalY = dismissOffsetY.value
                        if (abs(finalY) > dismissThresholdPx) {
                            val targetY = if (finalY > 0f) {
                                containerSize.height.toFloat()
                            } else {
                                -containerSize.height.toFloat()
                            }
                            scope.launch {
                                dismissOffsetY.animateTo(
                                    targetValue = targetY,
                                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                )
                            }
                            onVerticalDismiss(finalY)
                        } else {
                            scope.launch {
                                dismissOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                            }
                            onVerticalDragProgress(1f)
                        }
                    } else if (scaleAnim.value < 1.05f && (scaleAnim.value != 1f || offsetAnim.value != Offset.Zero)) {
                        scope.launch {
                            val specF = tween<Float>(180, easing = FastOutSlowInEasing)
                            val specO = tween<Offset>(180, easing = FastOutSlowInEasing)
                            coroutineScope {
                                launch { scaleAnim.animateTo(1f, specF) }
                                launch { offsetAnim.animateTo(Offset.Zero, specO) }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        SubcomposeAsyncImage(
            model = imageRequest,
            contentDescription = "图片预览",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scaleAnim.value * dragDismissScale,
                    scaleY = scaleAnim.value * dragDismissScale,
                    translationX = offsetAnim.value.x,
                    translationY = offsetAnim.value.y + currentDragY,
                ),
            loading = {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp), strokeWidth = 2.5.dp)
                }
            },
            error = {
                Column(
                    modifier = Modifier
                        .clickable { retryNonce++ }
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(36.dp),
                    )
                    Text("图片加载失败，点击重试", color = Color.White, fontSize = 14.sp)
                }
            },
        )
    }
}
