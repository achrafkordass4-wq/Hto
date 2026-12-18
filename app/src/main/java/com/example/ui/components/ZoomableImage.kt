package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.privacyImageBlur
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Gallery-grade ZoomableImage:
 * - Zero per-frame coroutine allocation during interactive pinch/pan gestures (synchronous mutableFloatStateOf + graphicsLayer).
 * - Smooth spring settlement only on gesture release, double-tap, or resetKey changes.
 * - Seamless transition from 1280px base image to 2048px hi-res using placeholderMemoryCacheKey without flicker.
 * - Optional thumbnail Referer & cache key prefix for reuse across E-Kentai Reader and PhotoSets.
 */
@Composable
fun ZoomableImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    thumbnailModel: Any? = null,
    thumbnailReferer: String? = null,
    thumbnailCacheKeyPrefix: String = "photoset_thumb_",
    useSimpleWhiteSpinner: Boolean = false,
    resetKey: Any? = null,
    onZoomChanged: ((Boolean) -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    onNavigateNext: (() -> Unit)? = null,
    onNavigatePrevious: (() -> Unit)? = null,
    onImageError: (() -> Unit)? = null,
    onImageLoadedDimensions: ((Int, Int) -> Unit)? = null
) {
    val coroutineScope = rememberCoroutineScope()

    var displayScale by remember { mutableFloatStateOf(1f) }
    var displayOffsetX by remember { mutableFloatStateOf(0f) }
    var displayOffsetY by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun animateSettleTo(
        targetScale: Float,
        targetOffsetX: Float,
        targetOffsetY: Float,
        onFinished: (() -> Unit)? = null
    ) {
        settleJob?.cancel()
        settleJob = coroutineScope.launch {
            val sAnim = Animatable(displayScale)
            val xAnim = Animatable(displayOffsetX)
            val yAnim = Animatable(displayOffsetY)
            coroutineScope {
                launch {
                    sAnim.animateTo(targetScale, AppMotion.DefaultFloatSpec) {
                        displayScale = value
                    }
                }
                launch {
                    xAnim.animateTo(targetOffsetX, AppMotion.DefaultFloatSpec) {
                        displayOffsetX = value
                    }
                }
                launch {
                    yAnim.animateTo(targetOffsetY, AppMotion.DefaultFloatSpec) {
                        displayOffsetY = value
                    }
                }
            }
            onFinished?.invoke()
        }
    }

    // Reset zoom and offsets automatically when resetKey changes (e.g. pager page changed or BackHandler reset)
    LaunchedEffect(resetKey) {
        settleJob?.cancel()
        if (displayScale > 1.05f) {
            animateSettleTo(1f, 0f, 0f)
        } else {
            displayScale = 1f
            displayOffsetX = 0f
            displayOffsetY = 0f
        }
    }

    val isBetaTest = LocalBetaTestPrivacy.current
    val isZoomed by remember { derivedStateOf { displayScale > 1.05f } }
    LaunchedEffect(isZoomed) {
        onZoomChanged?.invoke(isZoomed)
    }

    val context = LocalContext.current
    val actualModel = remember(model) {
        if (model is String && model.contains("e1.cum.st")) {
            model.replace("e1.cum.st", "cdn.cum.st")
        } else {
            model
        }
    }

    var isImageLoaded by remember(actualModel) { mutableStateOf(false) }
    var isImageError by remember(actualModel) { mutableStateOf(false) }
    var hasRequestedHiRes by remember(actualModel) { mutableStateOf(false) }

    val wantsHiRes by remember { derivedStateOf { displayScale > 1.35f } }
    LaunchedEffect(wantsHiRes) {
        if (wantsHiRes && !hasRequestedHiRes) {
            hasRequestedHiRes = true
        }
    }

    val decodeDim = if (hasRequestedHiRes) 2048 else 1280
    val baseMemKey = remember(actualModel) {
        when (actualModel) {
            is String -> "zoom_base_$actualModel"
            is ImageRequest -> actualModel.memoryCacheKey?.toString()
            else -> null
        }
    }
    val imageRequest = remember(actualModel, decodeDim, baseMemKey, context) {
        if (actualModel is ImageRequest) {
            actualModel
        } else {
            ImageRequest.Builder(context)
                .data(actualModel)
                .size(decodeDim, decodeDim)
                .precision(Precision.INEXACT)
                .apply {
                    if (baseMemKey != null) {
                        val key = if (decodeDim > 1280) "zoom_hires_$actualModel" else baseMemKey
                        memoryCacheKey(key)
                        if (decodeDim > 1280) {
                            placeholderMemoryCacheKey(baseMemKey)
                        }
                    }
                }
                .crossfade(if (hasRequestedHiRes) 0 else 180)
                .allowHardware(true)
                .build()
        }
    }

    val thumbRequest = remember(thumbnailModel, thumbnailReferer, thumbnailCacheKeyPrefix, useSimpleWhiteSpinner, context) {
        when (thumbnailModel) {
            null -> null
            is ImageRequest -> thumbnailModel
            is String -> ImageRequest.Builder(context)
                .data(thumbnailModel)
                .size(if (useSimpleWhiteSpinner) 512 else 360, if (useSimpleWhiteSpinner) 512 else 480)
                .precision(Precision.INEXACT)
                .apply {
                    if (!thumbnailReferer.isNullOrBlank()) {
                        addHeader("Referer", thumbnailReferer)
                    }
                    if (thumbnailCacheKeyPrefix.isNotBlank()) {
                        memoryCacheKey("${thumbnailCacheKeyPrefix}$thumbnailModel")
                    }
                }
                .diskCacheKey(thumbnailModel)
                .allowHardware(true)
                .crossfade(false)
                .build()
            else -> thumbnailModel
        }
    }

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnNavNext by rememberUpdatedState(onNavigateNext)
    val currentOnNavPrev by rememberUpdatedState(onNavigatePrevious)
    val currentOnImageError by rememberUpdatedState(onImageError)
    val currentOnDimensions by rememberUpdatedState(onImageLoadedDimensions)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { currentOnTap?.invoke() },
                    onDoubleTap = { tapOffset ->
                        if (displayScale > 1.05f) {
                            animateSettleTo(1f, 0f, 0f)
                        } else {
                            val targetScale = 2.75f
                            if (containerSize.width > 0 && containerSize.height > 0) {
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val focus = tapOffset - center
                                val maxOffsetX = (containerSize.width * (targetScale - 1f) / 2f).coerceAtLeast(0f)
                                val maxOffsetY = (containerSize.height * (targetScale - 1f) / 2f).coerceAtLeast(0f)
                                val targetOffsetX = (-focus.x * (targetScale - 1f)).coerceIn(-maxOffsetX, maxOffsetX)
                                val targetOffsetY = (-focus.y * (targetScale - 1f)).coerceIn(-maxOffsetY, maxOffsetY)
                                animateSettleTo(targetScale, targetOffsetX, targetOffsetY)
                            } else {
                                animateSettleTo(targetScale, 0f, 0f)
                            }
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    settleJob?.cancel()

                    var overscrollX = 0f

                    do {
                        val event = awaitPointerEvent()
                        val pressedPointers = event.changes.filter { it.pressed }
                        val pressedCount = pressedPointers.size

                        if (pressedCount >= 2) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)

                            if (containerSize.width > 0 && containerSize.height > 0) {
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val focus = centroid - center
                                val currentScale = displayScale
                                val newScale = (currentScale * zoom).coerceIn(0.75f, 6.0f)
                                val effectiveZoom = if (currentScale > 0f) newScale / currentScale else zoom

                                val currentOffsetX = displayOffsetX
                                val currentOffsetY = displayOffsetY

                                displayScale = newScale
                                displayOffsetX = currentOffsetX + (focus.x - currentOffsetX) * (1f - effectiveZoom) + pan.x
                                displayOffsetY = currentOffsetY + (focus.y - currentOffsetY) * (1f - effectiveZoom) + pan.y
                            }

                            event.changes.forEach {
                                if (it.positionChanged()) it.consume()
                            }
                        } else if (pressedCount == 1 && displayScale > 1.05f) {
                            val pan = event.calculatePan()
                            val currentScale = displayScale
                            val maxOffsetX = (containerSize.width * (currentScale - 1f) / 2f).coerceAtLeast(0f)
                            val maxOffsetY = (containerSize.height * (currentScale - 1f) / 2f).coerceAtLeast(0f)

                            val targetX = displayOffsetX + pan.x
                            val targetY = (displayOffsetY + pan.y).coerceIn(-maxOffsetY, maxOffsetY)

                            val finalX = when {
                                targetX > maxOffsetX -> {
                                    val over = targetX - maxOffsetX
                                    overscrollX = over
                                    maxOffsetX + over * 0.35f
                                }
                                targetX < -maxOffsetX -> {
                                    val over = targetX - (-maxOffsetX)
                                    overscrollX = over
                                    -maxOffsetX + over * 0.35f
                                }
                                else -> {
                                    overscrollX = 0f
                                    targetX
                                }
                            }

                            displayOffsetX = finalX
                            displayOffsetY = targetY

                            event.changes.forEach {
                                if (it.positionChanged()) it.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    // Gesture released (fingers lifted)
                    val currentScale = displayScale
                    if (currentScale < 1.05f) {
                        animateSettleTo(1f, 0f, 0f)
                    } else {
                        val finalScale = currentScale.coerceIn(1f, 5f)
                        val maxOffsetX = (containerSize.width * (finalScale - 1f) / 2f).coerceAtLeast(0f)
                        val maxOffsetY = (containerSize.height * (finalScale - 1f) / 2f).coerceAtLeast(0f)
                        val overscrollThreshold = (containerSize.width * 0.16f).coerceAtLeast(70f)
                        if (overscrollX > overscrollThreshold && currentOnNavPrev != null) {
                            animateSettleTo(1f, 0f, 0f) {
                                currentOnNavPrev?.invoke()
                            }
                        } else if (overscrollX < -overscrollThreshold && currentOnNavNext != null) {
                            animateSettleTo(1f, 0f, 0f) {
                                currentOnNavNext?.invoke()
                            }
                        } else {
                            val clampedX = displayOffsetX.coerceIn(-maxOffsetX, maxOffsetX)
                            val clampedY = displayOffsetY.coerceIn(-maxOffsetY, maxOffsetY)
                            animateSettleTo(finalScale, clampedX, clampedY)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Instant progressive thumbnail underlay or resilient fallback when temporary signed URL expires
        if (thumbRequest != null && ((!useSimpleWhiteSpinner && !isImageLoaded) || isImageError)) {
            AsyncImage(
                model = thumbRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = displayScale
                        scaleY = displayScale
                        translationX = displayOffsetX
                        translationY = displayOffsetY
                    }
                    .privacyImageBlur(isBetaTest)
            )
        }

        if (!isImageError) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                onSuccess = { state ->
                    isImageLoaded = true
                    isImageError = false
                    val w = state.result.drawable.intrinsicWidth
                    val h = state.result.drawable.intrinsicHeight
                    if (w > 0 && h > 0) {
                        currentOnDimensions?.invoke(w, h)
                    }
                },
                onError = {
                    isImageLoaded = true
                    isImageError = true
                    currentOnImageError?.invoke()
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = displayScale
                        scaleY = displayScale
                        translationX = displayOffsetX
                        translationY = displayOffsetY
                    }
                    .privacyImageBlur(isBetaTest)
            )
        }

        if (!isImageLoaded && !isImageError) {
            CircularProgressIndicator(
                color = if (useSimpleWhiteSpinner) Color.White else LocalAccentColor.current,
                trackColor = if (useSimpleWhiteSpinner) Color.White.copy(alpha = 0.16f) else LocalAccentColor.current.copy(alpha = 0.16f),
                strokeWidth = 2.5.dp,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .size(34.dp)
                    .align(Alignment.Center)
            )
        }
    }
}
