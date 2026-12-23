package com.ningyvu.mteam.ui.components

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

private data class HeroTransform(
    val scale: Float,
    val tx: Float,
    val ty: Float,
)

@Composable
fun ImagePreviewOverlay(
    images: List<String>,
    initialIndex: Int,
    sourceBounds: Rect?,
    boundsLookup: (String) -> Rect? = { null },
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    val safeStart = initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { images.size })
    val scope = rememberCoroutineScope()

    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var showChrome by remember { mutableStateOf(true) }

    // Open animation: 0f (at sourceBounds) -> 1f (full-screen)
    val openProgress = remember { Animatable(0f) }

    // Unified dismiss animation: 0f (release pose) -> 1f (back at target thumbnail bounds)
    var isDismissing by remember { mutableStateOf(false) }
    val dismissProgress = remember { Animatable(0f) }
    var releaseScale by remember { mutableFloatStateOf(1f) }
    var releaseTy by remember { mutableFloatStateOf(0f) }
    var releaseScrimFactor by remember { mutableFloatStateOf(1f) }

    // Live vertical drag state reported by the active page
    var liveDragY by remember { mutableFloatStateOf(0f) }
    var liveDragScale by remember { mutableFloatStateOf(1f) }
    var liveDragAlphaFactor by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(Unit) {
        openProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        )
    }

    fun computeTargetTransform(bounds: Rect?): HeroTransform {
        if (bounds == null || overlaySize.width <= 0 || overlaySize.height <= 0) {
            return HeroTransform(scale = 0.85f, tx = 0f, ty = 0f)
        }
        val sx = bounds.width / overlaySize.width.toFloat()
        val sy = bounds.height / overlaySize.height.toFloat()
        return HeroTransform(
            scale = maxOf(sx, sy).coerceIn(0.18f, 1f),
            tx = bounds.center.x - overlaySize.width / 2f,
            ty = bounds.center.y - overlaySize.height / 2f,
        )
    }

    fun triggerAnimatedDismiss(
        fromDragY: Float = 0f,
        fromDragScale: Float = 1f,
        fromAlphaFactor: Float = 1f,
    ) {
        if (isDismissing) return
        isDismissing = true
        releaseScale = fromDragScale
        releaseTy = fromDragY
        releaseScrimFactor = fromAlphaFactor
        liveDragY = 0f
        liveDragScale = 1f
        scope.launch {
            dismissProgress.snapTo(0f)
            dismissProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            )
            onDismiss()
        }
    }

    BackHandler(enabled = !isDismissing) {
        triggerAnimatedDismiss()
    }

    val currentUrl = images[pagerState.currentPage]
    val returnBounds = boundsLookup(currentUrl)
        ?: if (pagerState.currentPage == safeStart) sourceBounds else null

    val hasOpenBounds = sourceBounds != null && overlaySize.width > 0 && overlaySize.height > 0
    val hasReturnBounds = returnBounds != null && overlaySize.width > 0 && overlaySize.height > 0

    val containerScale: Float
    val containerTx: Float
    val containerTy: Float
    val containerAlpha: Float
    val scrimAlpha: Float
    val chromeAlpha: Float

    if (isDismissing) {
        val t = dismissProgress.value
        val target = computeTargetTransform(returnBounds)
        containerScale = lerp(releaseScale, target.scale, t)
        containerTx = lerp(0f, target.tx, t)
        containerTy = lerp(releaseTy, target.ty, t)
        containerAlpha = if (hasReturnBounds) {
            ((1f - t) * 3.5f).coerceIn(0f, 1f)
        } else {
            (1f - t).coerceIn(0f, 1f)
        }
        scrimAlpha = (0.96f * releaseScrimFactor * (1f - t)).coerceIn(0f, 0.96f)
        chromeAlpha = (releaseScrimFactor * (1f - t * 2f)).coerceIn(0f, 1f)
    } else {
        val p = openProgress.value
        val start = computeTargetTransform(sourceBounds)
        containerScale = lerp(start.scale, 1f, p) * liveDragScale
        containerTx = lerp(start.tx, 0f, p)
        containerTy = lerp(start.ty, 0f, p) + liveDragY
        containerAlpha = if (hasOpenBounds) (p * 3f).coerceIn(0f, 1f) else p
        scrimAlpha = (0.96f * p * liveDragAlphaFactor).coerceIn(0f, 0.96f)
        chromeAlpha = (p * liveDragAlphaFactor).coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { overlaySize = it }
            .background(Color.Black.copy(alpha = scrimAlpha)),
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isDismissing,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = containerScale
                    scaleY = containerScale
                    translationX = containerTx
                    translationY = containerTy
                    alpha = containerAlpha
                },
        ) { page ->
            ZoomableDismissibleImagePage(
                imageUrl = images[page],
                isCurrentPage = pagerState.currentPage == page,
                isDismissing = isDismissing,
                onSingleTap = { showChrome = !showChrome },
                onVerticalDragChange = { dy, scale, alphaFactor ->
                    liveDragY = dy
                    liveDragScale = scale
                    liveDragAlphaFactor = alphaFactor
                },
                onVerticalDismiss = { dy, scale, alphaFactor ->
                    triggerAnimatedDismiss(
                        fromDragY = dy,
                        fromDragScale = scale,
                        fromAlphaFactor = alphaFactor,
                    )
                },
            )
        }

        // Top bar: current/total counter + close button (toggled by single tap)
        AnimatedVisibility(
            visible = showChrome && !isDismissing,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .graphicsLayer { alpha = chromeAlpha },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
}

private fun lerp(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

@Composable
private fun ZoomableDismissibleImagePage(
    imageUrl: String,
    isCurrentPage: Boolean,
    isDismissing: Boolean,
    onSingleTap: () -> Unit,
    onVerticalDragChange: (dy: Float, scale: Float, alphaFactor: Float) -> Unit,
    onVerticalDismiss: (dy: Float, scale: Float, alphaFactor: Float) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val flingDecay = rememberSplineBasedDecay<Float>()

    val dismissThresholdPx = with(density) { 100.dp.toPx() }
    val touchSlopPx = with(density) { 8.dp.toPx() }
    val doubleTapSlopPx = with(density) { 56.dp.toPx() }
    val oneHandZoomPxPerLogUnit = with(density) { 190.dp.toPx() }

    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }
    val dragBackAnim = remember { Animatable(0f) }
    var flingJob by remember { mutableStateOf<Job?>(null) }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var retryNonce by remember(imageUrl) { mutableIntStateOf(0) }

    fun maxOffsetX(scale: Float): Float =
        if (scale <= 1f || containerSize.width <= 0) 0f else (containerSize.width * (scale - 1f)) / 2f

    fun maxOffsetY(scale: Float): Float =
        if (scale <= 1f || containerSize.height <= 0) 0f else (containerSize.height * (scale - 1f)) / 2f

    fun clampOffset(raw: Offset, scale: Float): Offset {
        val mx = maxOffsetX(scale)
        val my = maxOffsetY(scale)
        return Offset(
            x = raw.x.coerceIn(-mx, mx),
            y = raw.y.coerceIn(-my, my),
        )
    }

    fun stopFlingAndClearBounds() {
        flingJob?.cancel()
        flingJob = null
        offsetXAnim.updateBounds(null, null)
        offsetYAnim.updateBounds(null, null)
    }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            stopFlingAndClearBounds()
            if (scaleAnim.value != 1f) scaleAnim.snapTo(1f)
            if (offsetXAnim.value != 0f) offsetXAnim.snapTo(0f)
            if (offsetYAnim.value != 0f) offsetYAnim.snapTo(0f)
        }
    }

    fun dragScaleFor(dy: Float): Float {
        val h = containerSize.height.coerceAtLeast(1).toFloat()
        return (1f - abs(dy) / (h * 1.4f)).coerceIn(0.68f, 1f)
    }

    fun dragAlphaFor(dy: Float): Float {
        val h = containerSize.height.coerceAtLeast(1).toFloat()
        return (1f - abs(dy) / (h * 0.48f)).coerceIn(0.15f, 1f)
    }

    fun animateDoubleTapZoom(tapOffset: Offset) {
        stopFlingAndClearBounds()
        scope.launch {
            val animSpec = tween<Float>(durationMillis = 260, easing = FastOutSlowInEasing)
            if (scaleAnim.value > 1.2f) {
                coroutineScope {
                    launch { scaleAnim.animateTo(1f, animSpec) }
                    launch { offsetXAnim.animateTo(0f, animSpec) }
                    launch { offsetYAnim.animateTo(0f, animSpec) }
                }
            } else {
                val targetScale = 2.6f
                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                val rawTargetOffset = (center - tapOffset) * (targetScale - 1f)
                val clamped = clampOffset(rawTargetOffset, targetScale)
                coroutineScope {
                    launch { scaleAnim.animateTo(targetScale, animSpec) }
                    launch { offsetXAnim.animateTo(clamped.x, animSpec) }
                    launch { offsetYAnim.animateTo(clamped.y, animSpec) }
                }
            }
        }
    }

    fun launchPanFling(vx: Float, vy: Float) {
        val currentScale = scaleAnim.value
        if (currentScale <= 1.02f) return
        val mx = maxOffsetX(currentScale)
        val my = maxOffsetY(currentScale)
        if (mx <= 0f && my <= 0f) return

        flingJob?.cancel()
        flingJob = scope.launch {
            offsetXAnim.updateBounds(-mx, mx)
            offsetYAnim.updateBounds(-my, my)
            coroutineScope {
                if (abs(vx) > 60f && mx > 0f) {
                    launch { offsetXAnim.animateDecay(initialVelocity = vx, animationSpec = flingDecay) }
                }
                if (abs(vy) > 60f && my > 0f) {
                    launch { offsetYAnim.animateDecay(initialVelocity = vy, animationSpec = flingDecay) }
                }
            }
        }
    }

    val imageRequest = remember(imageUrl, retryNonce) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .setParameter("retry", retryNonce, memoryCacheKey = null)
            .allowHardware(false)
            .crossfade(true)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(dismissThresholdPx, touchSlopPx, isDismissing) {
                if (isDismissing) return@pointerInput
                var lastTapUpTime = 0L
                var lastTapUpPos = Offset.Zero
                var pendingSingleTapJob: Job? = null

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Immediately catch any in-flight fling animation when finger touches down
                    stopFlingAndClearBounds()

                    val downTime = SystemClock.uptimeMillis()
                    val downPos = down.position

                    val isSecondTap = lastTapUpTime > 0L &&
                        (downTime - lastTapUpTime) <= viewConfig.doubleTapTimeoutMillis &&
                        (downPos - lastTapUpPos).getDistance() <= doubleTapSlopPx

                    if (isSecondTap) {
                        pendingSingleTapJob?.cancel()
                        pendingSingleTapJob = null
                        lastTapUpTime = 0L

                        val startScale = scaleAnim.value
                        val startOffset = Offset(offsetXAnim.value, offsetYAnim.value)
                        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                        val anchorFromCenter = downPos - center
                        var oneHandDragStarted = false
                        var switchedToPinch = false
                        var cumulativeDy = 0f

                        do {
                            val event = awaitPointerEvent()
                            val pointerCount = event.changes.count { it.pressed }
                            if (pointerCount >= 2) {
                                switchedToPinch = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val prevScale = scaleAnim.value
                                val nextScale = (prevScale * zoomChange).coerceIn(1f, 4.5f)
                                val nextOffset = if (nextScale <= 1.01f) {
                                    Offset.Zero
                                } else {
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    val zoomDelta = if (prevScale > 0f) nextScale / prevScale else 1f
                                    val curOffset = Offset(offsetXAnim.value, offsetYAnim.value)
                                    val adjusted = if (centroid != Offset.Unspecified) {
                                        val fromCenter = centroid - center
                                        (curOffset - fromCenter) * zoomDelta + fromCenter + panChange
                                    } else {
                                        curOffset + panChange
                                    }
                                    clampOffset(adjusted, nextScale)
                                }
                                scope.launch {
                                    scaleAnim.snapTo(nextScale)
                                    offsetXAnim.snapTo(nextOffset.x)
                                    offsetYAnim.snapTo(nextOffset.y)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pointerCount == 1 && !switchedToPinch) {
                                val pan = event.calculatePan()
                                if (pan != Offset.Zero) {
                                    cumulativeDy += pan.y
                                    if (!oneHandDragStarted && abs(cumulativeDy) > touchSlopPx) {
                                        oneHandDragStarted = true
                                    }
                                    if (oneHandDragStarted) {
                                        val factor = exp((cumulativeDy / oneHandZoomPxPerLogUnit).toDouble()).toFloat()
                                        val nextScale = (startScale * factor).coerceIn(1f, 4.5f)
                                        val nextOffset = if (nextScale <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            val ratio = if (startScale > 0f) nextScale / startScale else 1f
                                            val target = (startOffset - anchorFromCenter) * ratio + anchorFromCenter
                                            clampOffset(target, nextScale)
                                        }
                                        scope.launch {
                                            scaleAnim.snapTo(nextScale)
                                            offsetXAnim.snapTo(nextOffset.x)
                                            offsetYAnim.snapTo(nextOffset.y)
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (!oneHandDragStarted && !switchedToPinch) {
                            animateDoubleTapZoom(downPos)
                        } else if (scaleAnim.value < 1.05f && (scaleAnim.value != 1f || offsetXAnim.value != 0f || offsetYAnim.value != 0f)) {
                            scope.launch {
                                val spec = tween<Float>(180, easing = FastOutSlowInEasing)
                                coroutineScope {
                                    launch { scaleAnim.animateTo(1f, spec) }
                                    launch { offsetXAnim.animateTo(0f, spec) }
                                    launch { offsetYAnim.animateTo(0f, spec) }
                                }
                            }
                        }
                        return@awaitEachGesture
                    }

                    // Regular first touch: tap, pinch, zoomed pan + fling, horizontal swipe, or vertical swipe-to-dismiss
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var verticalDismissLocked = false
                    var horizontalSwipeLocked = false
                    var movedBeyondSlop = false
                    var usedMultiTouch = false
                    var pannedWhileZoomed = false
                    var totalDx = 0f
                    var totalDy = 0f
                    var currentDragY = 0f

                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        val isZooming = pointerCount >= 2 || abs(zoomChange - 1f) > 0.005f
                        val isZoomed = scaleAnim.value > 1.02f

                        if (pointerCount >= 2) usedMultiTouch = true

                        if (isZooming || isZoomed) {
                            if (panChange != Offset.Zero || abs(zoomChange - 1f) > 0.005f) {
                                totalDx += panChange.x
                                totalDy += panChange.y
                                if (abs(totalDx) > touchSlopPx || abs(totalDy) > touchSlopPx || isZooming) {
                                    movedBeyondSlop = true
                                }
                            }
                            if (pointerCount == 1 && !usedMultiTouch) {
                                val activeChange = event.changes.firstOrNull { it.pressed }
                                if (activeChange != null) {
                                    velocityTracker.addPosition(activeChange.uptimeMillis, activeChange.position)
                                    if (movedBeyondSlop) pannedWhileZoomed = true
                                }
                            }
                            if (verticalDismissLocked) {
                                verticalDismissLocked = false
                                currentDragY = 0f
                                onVerticalDragChange(0f, 1f, 1f)
                            }
                            val prevScale = scaleAnim.value
                            val nextScale = (prevScale * zoomChange).coerceIn(1f, 4.5f)
                            val nextOffset = if (nextScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val zoomDelta = if (prevScale > 0f) nextScale / prevScale else 1f
                                val curOffset = Offset(offsetXAnim.value, offsetYAnim.value)
                                val adjusted = if (centroid != Offset.Unspecified && isZooming) {
                                    val fromCenter = centroid - center
                                    (curOffset - fromCenter) * zoomDelta + fromCenter + panChange
                                } else {
                                    curOffset + panChange
                                }
                                clampOffset(adjusted, nextScale)
                            }
                            scope.launch {
                                scaleAnim.snapTo(nextScale)
                                offsetXAnim.snapTo(nextOffset.x)
                                offsetYAnim.snapTo(nextOffset.y)
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        } else if (pointerCount == 1 && panChange != Offset.Zero) {
                            totalDx += panChange.x
                            totalDy += panChange.y
                            if (abs(totalDx) > touchSlopPx || abs(totalDy) > touchSlopPx) {
                                movedBeyondSlop = true
                            }

                            if (!verticalDismissLocked && !horizontalSwipeLocked) {
                                if (abs(totalDy) > touchSlopPx && abs(totalDy) > abs(totalDx) * 1.2f) {
                                    verticalDismissLocked = true
                                } else if (abs(totalDx) > touchSlopPx && abs(totalDx) > abs(totalDy)) {
                                    horizontalSwipeLocked = true
                                }
                            }

                            if (verticalDismissLocked) {
                                currentDragY += panChange.y
                                onVerticalDragChange(
                                    currentDragY,
                                    dragScaleFor(currentDragY),
                                    dragAlphaFor(currentDragY),
                                )
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    val upTime = SystemClock.uptimeMillis()
                    if (!movedBeyondSlop && !usedMultiTouch && (upTime - downTime) <= viewConfig.longPressTimeoutMillis) {
                        lastTapUpTime = upTime
                        lastTapUpPos = downPos
                        pendingSingleTapJob?.cancel()
                        pendingSingleTapJob = scope.launch {
                            delay(viewConfig.doubleTapTimeoutMillis)
                            onSingleTap()
                        }
                    } else if (pannedWhileZoomed && !usedMultiTouch && scaleAnim.value > 1.02f) {
                        lastTapUpTime = 0L
                        val velocity = velocityTracker.calculateVelocity()
                        launchPanFling(velocity.x, velocity.y)
                    } else if (verticalDismissLocked) {
                        lastTapUpTime = 0L
                        if (abs(currentDragY) > dismissThresholdPx) {
                            onVerticalDismiss(
                                currentDragY,
                                dragScaleFor(currentDragY),
                                dragAlphaFor(currentDragY),
                            )
                        } else {
                            val startY = currentDragY
                            scope.launch {
                                dragBackAnim.snapTo(startY)
                                dragBackAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                ) {
                                    onVerticalDragChange(value, dragScaleFor(value), dragAlphaFor(value))
                                }
                            }
                        }
                    } else if (scaleAnim.value < 1.05f && (scaleAnim.value != 1f || offsetXAnim.value != 0f || offsetYAnim.value != 0f)) {
                        scope.launch {
                            val spec = tween<Float>(180, easing = FastOutSlowInEasing)
                            coroutineScope {
                                launch { scaleAnim.animateTo(1f, spec) }
                                launch { offsetXAnim.animateTo(0f, spec) }
                                launch { offsetYAnim.animateTo(0f, spec) }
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
                    scaleX = scaleAnim.value,
                    scaleY = scaleAnim.value,
                    translationX = offsetXAnim.value,
                    translationY = offsetYAnim.value,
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
