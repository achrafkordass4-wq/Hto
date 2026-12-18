package com.example.ui.components

import android.graphics.BitmapFactory
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.annotation.ExperimentalCoilApi
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.data.util.ActorPhotoFraming
import com.example.downloads.DownloadStorage
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur
import com.example.util.ProfileImageOptimizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Defines which circular image representation [ProfilePicturePreviewModal] renders.
 */
@Immutable
sealed interface ProfilePreviewImage {
    @Immutable
    data class Actor(
        val rawUrl: String,
        val posX: Float = ActorPhotoFraming.DEFAULT_POS_X,
        val posY: Float = ActorPhotoFraming.DEFAULT_POS_Y,
        val zoom: Float = ActorPhotoFraming.DEFAULT_ZOOM
    ) : ProfilePreviewImage

    @Immutable
    data class StudioLogo(
        val logoUrl: String,
        val backgroundColor: Color,
        val fallbackDrawableRes: Int? = null,
        val fallbackInitials: String = "S",
        val borderColor: Color = Color.White.copy(alpha = 0.28f)
    ) : ProfilePreviewImage
}

/**
 * Contextual action button displayed beneath the expanded profile circle.
 */
@Immutable
data class ProfilePreviewAction(
    val label: String,
    val icon: AppIconRole,
    val isActive: Boolean = false,
    val activeContainerColor: Color? = null,
    val activeContentColor: Color? = null,
    val dismissOnClick: Boolean = true,
    val testTag: String,
    val onClick: () -> Unit
)

@Immutable
private data class ResolvedPreviewMediaInfo(
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val fileSizeBytes: Long = 0L,
    val isCroppedLocal: Boolean = false
) {
    val hasAnyInfo: Boolean
        get() = (widthPx > 0 && heightPx > 0) || fileSizeBytes > 0L
}

private val PreviewHeartRose = Color(0xFFF43F5E)

/**
 * Instagram-style expanded profile picture preview modal with real hardware backdrop blur
 * (API 31+ cross-window blur with smooth frosted dark scrim fallback), image dimensions /
 * cropped file size badge, and contextual action pills below the circle.
 */
@OptIn(ExperimentalCoilApi::class)
@Composable
fun ProfilePicturePreviewModal(
    displayName: String,
    image: ProfilePreviewImage,
    actions: List<ProfilePreviewAction>,
    onDismiss: () -> Unit,
    showImageSizeBadge: Boolean = true
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val isBetaTest = LocalBetaTestPrivacy.current

    val progress = remember { Animatable(0f) }
    val scale = remember { Animatable(0.76f) }
    var isDismissing by remember { mutableStateOf(false) }

    val blurRadiusPx = remember(density) { with(density) { 28.dp.roundToPx() } }
    val isCrossWindowBlurSupported = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val wm = context.getSystemService(WindowManager::class.java)
                wm?.isCrossWindowBlurEnabled == true
            }.getOrDefault(false)
        } else {
            false
        }
    }

    LaunchedEffect(Unit) {
        launch {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 210)
            )
        }
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    fun triggerDismiss(afterDismiss: (() -> Unit)? = null) {
        if (isDismissing) return
        isDismissing = true
        coroutineScope.launch {
            launch {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 150)
                )
            }
            launch {
                scale.animateTo(
                    targetValue = 0.86f,
                    animationSpec = tween(durationMillis = 150)
                )
            }.join()
            onDismiss()
            afterDismiss?.invoke()
        }
    }

    var intrinsicDimensions by remember(image) { mutableStateOf(0 to 0) }
    var resolvedMediaInfo by remember(image) { mutableStateOf(ResolvedPreviewMediaInfo()) }

    LaunchedEffect(image, intrinsicDimensions, showImageSizeBadge) {
        if (!showImageSizeBadge) return@LaunchedEffect
        val info = withContext(Dispatchers.IO) {
            when (image) {
                is ProfilePreviewImage.Actor -> {
                    val cleanUrl = image.rawUrl.trim()
                    val croppedFile = if (cleanUrl.isNotEmpty()) {
                        ProfileImageOptimizer.getCachedActorFile(
                            context = context,
                            rawUrl = cleanUrl,
                            posX = image.posX,
                            posY = image.posY,
                            zoom = image.zoom
                        )
                    } else null

                    if (croppedFile != null && croppedFile.exists() && croppedFile.length() > 0L) {
                        val bounds = readImageBounds(croppedFile.absolutePath)
                        ResolvedPreviewMediaInfo(
                            widthPx = bounds.first.takeIf { it > 0 } ?: intrinsicDimensions.first,
                            heightPx = bounds.second.takeIf { it > 0 } ?: intrinsicDimensions.second,
                            fileSizeBytes = croppedFile.length(),
                            isCroppedLocal = true
                        )
                    } else {
                        val cachedSize = if (cleanUrl.isNotEmpty()) {
                            readCoilDiskCacheSize(context, cleanUrl)
                        } else 0L
                        ResolvedPreviewMediaInfo(
                            widthPx = intrinsicDimensions.first,
                            heightPx = intrinsicDimensions.second,
                            fileSizeBytes = cachedSize,
                            isCroppedLocal = false
                        )
                    }
                }

                is ProfilePreviewImage.StudioLogo -> {
                    val cleanUrl = image.logoUrl.trim()
                    var width = intrinsicDimensions.first
                    var height = intrinsicDimensions.second
                    var sizeBytes = 0L
                    if (cleanUrl.isNotEmpty()) {
                        val snapshot = runCatching {
                            context.imageLoader.diskCache?.openSnapshot(cleanUrl)
                        }.getOrNull()
                        if (snapshot != null) {
                            snapshot.use { snap ->
                                val file = snap.data.toFile()
                                if (file.exists() && file.length() > 0L) {
                                    sizeBytes = file.length()
                                    if (width <= 0 || height <= 0) {
                                        val bounds = readImageBounds(file.absolutePath)
                                        width = bounds.first
                                        height = bounds.second
                                    }
                                }
                            }
                        }
                    }
                    ResolvedPreviewMediaInfo(
                        widthPx = width,
                        heightPx = height,
                        fileSizeBytes = sizeBytes,
                        isCroppedLocal = false
                    )
                }
            }
        }
        resolvedMediaInfo = info
    }

    Dialog(
        onDismissRequest = { triggerDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        val view = LocalView.current
        DisposableEffect(view, blurRadiusPx) {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                window.setBackgroundDrawableResource(android.R.color.transparent)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        window.attributes = window.attributes.apply {
                            blurBehindRadius = blurRadiusPx
                        }
                        window.setBackgroundBlurRadius(blurRadiusPx)
                    }
                }
            }
            onDispose {
                if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        window.setBackgroundBlurRadius(0)
                    }
                }
            }
        }

        val baseScrimAlpha = if (isCrossWindowBlurSupported) 0.50f else 0.80f
        val backdropInteraction = remember { MutableInteractionSource() }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = (baseScrimAlpha - 0.08f).coerceAtLeast(0.30f)),
                            Color.Black.copy(alpha = (baseScrimAlpha + 0.14f).coerceAtMost(0.92f))
                        )
                    )
                )
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    onClick = { triggerDismiss() }
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("profile_picture_preview_modal"),
            contentAlignment = Alignment.Center
        ) {
            val circleSize = minOf(maxWidth - 72.dp, maxHeight * 0.42f, 286.dp)
                .coerceAtLeast(180.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (displayName.isNotBlank()) {
                    Text(
                        text = displayName,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.merge(
                            TextStyle(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    offset = Offset(0f, 2f),
                                    blurRadius = 10f
                                )
                            )
                        ),
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .testTag("profile_picture_preview_title")
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                }

                // Expanded Circular Avatar (absorbs taps so tapping the circle itself doesn't dismiss)
                Box(
                    modifier = Modifier
                        .size(circleSize)
                        .graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                            transformOrigin = TransformOrigin.Center
                        }
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("profile_picture_preview_image"),
                    contentAlignment = Alignment.Center
                ) {
                    when (image) {
                        is ProfilePreviewImage.Actor -> {
                            ExpandedActorCircleContent(
                                image = image,
                                displayName = displayName,
                                isBetaTest = isBetaTest,
                                onDimensionsResolved = { w, h ->
                                    if (w > 0 && h > 0 && intrinsicDimensions != (w to h)) {
                                        intrinsicDimensions = w to h
                                    }
                                }
                            )
                        }

                        is ProfilePreviewImage.StudioLogo -> {
                            ExpandedStudioCircleContent(
                                image = image,
                                displayName = displayName,
                                isBetaTest = isBetaTest,
                                onDimensionsResolved = { w, h ->
                                    if (w > 0 && h > 0 && intrinsicDimensions != (w to h)) {
                                        intrinsicDimensions = w to h
                                    }
                                }
                            )
                        }
                    }
                }

                if (showImageSizeBadge && resolvedMediaInfo.hasAnyInfo) {
                    Spacer(modifier = Modifier.height(16.dp))
                    ProfileImageSizeBadge(info = resolvedMediaInfo)
                }

                if (actions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationY = (1f - progress.value) * 24f
                            },
                        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.Top
                    ) {
                        actions.forEach { action ->
                            ProfilePreviewActionButton(
                                action = action,
                                onInvoke = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (action.dismissOnClick) {
                                        triggerDismiss(afterDismiss = action.onClick)
                                    } else {
                                        action.onClick()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedActorCircleContent(
    image: ProfilePreviewImage.Actor,
    displayName: String,
    isBetaTest: Boolean,
    onDimensionsResolved: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    val cleanUrl = image.rawUrl.trim()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1A1E)),
        contentAlignment = Alignment.Center
    ) {
        if (cleanUrl.isNotEmpty()) {
            val actorDisplay = remember(cleanUrl, image.posX, image.posY, image.zoom, context) {
                ProfileImageOptimizer.resolveActorDisplay(
                    context = context,
                    rawUrl = cleanUrl,
                    posX = image.posX,
                    posY = image.posY,
                    zoom = image.zoom,
                    sizePx = 1024,
                    crossfadeMs = 150,
                    memoryKeySuffix = "preview_1024"
                )
            }
            val painter = rememberAsyncImagePainter(model = actorDisplay.request)
            val state = painter.state
            val isError = state is AsyncImagePainter.State.Error
            val isLoading = state is AsyncImagePainter.State.Loading

            LaunchedEffect(state) {
                if (state is AsyncImagePainter.State.Success) {
                    val d = state.result.drawable
                    if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                        onDimensionsResolved(d.intrinsicWidth, d.intrinsicHeight)
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.06f))
                        .sharedShimmerBackground()
                )
            }

            if (!isError) {
                Image(
                    painter = painter,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(actorDisplay.biasX, actorDisplay.biasY),
                    modifier = Modifier
                        .fillMaxSize()
                        .privacyImageBlur(isBetaTest)
                        .applyActorZoomAndPan(actorDisplay.zoom, actorDisplay.biasX, actorDisplay.biasY)
                )
                if (isBetaTest && !isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PrivacyScrim)
                    )
                }
            } else {
                Icon(
                    imageVector = appIcon(AppIconRole.ACTOR),
                    contentDescription = displayName,
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(72.dp)
                )
            }
        } else {
            Icon(
                imageVector = appIcon(AppIconRole.ACTOR),
                contentDescription = displayName,
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(72.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.75.dp, Color.White.copy(alpha = 0.30f), CircleShape)
        )
    }
}

@Composable
private fun ExpandedStudioCircleContent(
    image: ProfilePreviewImage.StudioLogo,
    displayName: String,
    isBetaTest: Boolean,
    onDimensionsResolved: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    val cleanUrl = image.logoUrl.trim()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(image.backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        when {
            cleanUrl.isNotEmpty() -> {
                val request = remember(cleanUrl, context) {
                    ImageRequest.Builder(context)
                        .data(cleanUrl)
                        .size(1024, 1024)
                        .precision(Precision.INEXACT)
                        .allowHardware(true)
                        .memoryCacheKey("${cleanUrl}_preview_1024")
                        .diskCacheKey(cleanUrl)
                        .crossfade(true)
                        .build()
                }
                var isError by remember(cleanUrl) { mutableStateOf(false) }
                if (!isError) {
                    AsyncImage(
                        model = request,
                        contentDescription = displayName,
                        contentScale = ContentScale.Fit,
                        onSuccess = { state ->
                            val d = state.result.drawable
                            if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                                onDimensionsResolved(d.intrinsicWidth, d.intrinsicHeight)
                            }
                        },
                        onError = { isError = true },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp)
                            .privacyImageBlur(isBetaTest)
                    )
                    if (isBetaTest) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(PrivacyScrim)
                        )
                    }
                } else if (image.fallbackDrawableRes != null) {
                    Image(
                        painter = painterResource(id = image.fallbackDrawableRes),
                        contentDescription = displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp)
                            .privacyImageBlur(isBetaTest)
                    )
                } else {
                    Text(
                        text = image.fallbackInitials,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 56.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            image.fallbackDrawableRes != null -> {
                Image(
                    painter = painterResource(id = image.fallbackDrawableRes),
                    contentDescription = displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                        .privacyImageBlur(isBetaTest)
                )
            }

            else -> {
                Icon(
                    imageVector = appIcon(AppIconRole.STUDIO),
                    contentDescription = displayName,
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(72.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(2.dp, image.borderColor, CircleShape)
        )
    }
}

@Composable
private fun ProfileImageSizeBadge(info: ResolvedPreviewMediaInfo) {
    val label = buildString {
        if (info.isCroppedLocal) {
            append(stringResource(R.string.profile_preview_cropped_label))
        }
        if (info.widthPx > 0 && info.heightPx > 0) {
            if (isNotEmpty()) append(" • ")
            append("${info.widthPx} × ${info.heightPx}")
        }
        if (info.fileSizeBytes > 0L) {
            if (isNotEmpty()) append(" • ")
            append(DownloadStorage.formatBytes(info.fileSizeBytes))
        }
    }
    if (label.isEmpty()) return

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.8.dp, Color.White.copy(alpha = 0.20f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("profile_picture_preview_size_badge"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun ProfilePreviewActionButton(
    action: ProfilePreviewAction,
    onInvoke: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale = if (isPressed) 0.92f else 1f

    val targetContainer = when {
        action.isActive -> action.activeContainerColor ?: if (action.icon == AppIconRole.HEART) {
            PreviewHeartRose
        } else {
            Color.White
        }
        else -> Color.White.copy(alpha = 0.16f)
    }
    val targetContent = when {
        action.isActive -> action.activeContentColor ?: if (action.icon == AppIconRole.HEART) {
            Color.White
        } else {
            Color.Black
        }
        else -> Color.White
    }
    val animatedContainer by animateColorAsState(
        targetValue = targetContainer,
        label = "preview_action_container"
    )
    val animatedContent by animateColorAsState(
        targetValue = targetContent,
        label = "preview_action_content"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 68.dp, max = 92.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .testTag(action.testTag)
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(52.dp)
                .clip(CircleShape)
                .background(animatedContainer)
                .border(
                    width = 1.dp,
                    color = if (action.isActive) Color.Transparent else Color.White.copy(alpha = 0.24f),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = Color.White),
                    role = Role.Button,
                    onClick = onInvoke
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = appIcon(action.icon, isActive = action.isActive),
                contentDescription = action.label,
                tint = animatedContent,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = action.label,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextStyle.current.merge(
                TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.45f),
                        offset = Offset(0f, 1f),
                        blurRadius = 6f
                    )
                )
            )
        )
    }
}

private fun readImageBounds(filePath: String): Pair<Int, Int> {
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, opts)
        opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0)
    }.getOrDefault(0 to 0)
}

@OptIn(ExperimentalCoilApi::class)
private fun readCoilDiskCacheSize(context: android.content.Context, key: String): Long {
    return runCatching {
        context.imageLoader.diskCache?.openSnapshot(key)?.use { snapshot ->
            val file = snapshot.data.toFile()
            if (file.exists()) file.length() else 0L
        } ?: 0L
    }.getOrDefault(0L)
}
