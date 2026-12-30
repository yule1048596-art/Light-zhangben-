package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiMotionTokens
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.Text
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

private val FastSheetTopShape = MochiRoundedRectangle(28.dp)

@Composable
fun FastLedgerSheet(
    visible: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    titleContent: (@Composable () -> Unit)? = null,
    progress: Animatable<Float, AnimationVector1D> = remember { Animatable(0f, visibilityThreshold = 0.002f) },
    reuseWarmSnapshot: Boolean = false,
    warmSnapshotKey: Any = 0,
    onClosed: () -> Unit = {},
    color: Color = MochiDefaults.sheetBackground(),
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val scrimColor = MochiDefaults.scrim()
    val reduceMotion = mochiReduceMotion()
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val currentVisible by rememberUpdatedState(visible)
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val currentOnClosed by rememberUpdatedState(onClosed)
    val cachedSheetLayer = rememberGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
    }
    var sheetHeightPx by remember { mutableFloatStateOf(2200f) }
    var recordLayer by remember { mutableStateOf(true) }
    var animatingSprite by remember { mutableStateOf(false) }
    var settledOpen by remember { mutableStateOf(false) }
    var hasRecorded by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var recordedWarmSignature by remember { mutableStateOf<Any?>(null) }
    val warmSignature = remember(warmSnapshotKey, color, cs.onSurface) {
        Triple(warmSnapshotKey, color, cs.onSurface)
    }

    LaunchedEffect(warmSignature) {
        if (!currentVisible) {
            recordLayer = true
            try {
                withFrameNanos { }
                withFrameNanos { }
                if (!currentVisible) recordedWarmSignature = warmSignature
            } finally {
                if (!currentVisible) recordLayer = false
            }
        }
    }

    LaunchedEffect(visible, reduceMotion) {
        if (visible) {
            isDragging = false
            if (reduceMotion) {
                animatingSprite = false
                recordLayer = false
                progress.snapTo(1f)
                settledOpen = true
            } else {
                settledOpen = false
                val warmReady = reuseWarmSnapshot && hasRecorded && recordedWarmSignature == warmSignature
                if (!warmReady) {
                    recordLayer = true
                    try {
                        withFrameNanos { }
                        withFrameNanos { }
                        recordedWarmSignature = warmSignature
                    } finally {
                        recordLayer = false
                    }
                }
                animatingSprite = hasRecorded
                progress.animateTo(1f, MochiMotionTokens.Present)
                // Only run on normal completion; keep animatingSprite=true if interrupted mid-rise so sheet never flickers.
                animatingSprite = false
                if (currentVisible) settledOpen = true
            }
        } else {
            isDragging = false
            focusManager.clearFocus(force = true)
            if (reduceMotion) {
                settledOpen = false
                animatingSprite = false
                recordLayer = false
                progress.snapTo(0f)
                currentOnClosed()
            } else if (progress.value > 0.001f) {
                // Only re-capture when the live sheet was settled & interactive; mid-rise/mid-drag already has a live sprite!
                if (settledOpen || !hasRecorded || !animatingSprite) {
                    recordLayer = true
                    try {
                        withFrameNanos { }
                        withFrameNanos { }
                    } finally {
                        recordLayer = false
                    }
                    settledOpen = false
                    animatingSprite = hasRecorded
                }
                progress.animateTo(0f, MochiMotionTokens.Settle)
                // Only run on normal completion; keep animatingSprite=true if re-opened mid-fall.
                animatingSprite = false
                delay(120L)
                if (!currentVisible) currentOnClosed()
            } else {
                settledOpen = false
                animatingSprite = false
            }
        }
    }

    BackHandler(enabled = visible) { currentDismiss() }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Leaf scrim layer: uniform depth dim without harsh edges.
        val maxScrimAlpha = if (cs.isDark) 0.38f else 0.22f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) * maxScrimAlpha }
                .background(scrimColor),
        )
        if (visible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { currentDismiss() } },
            )
        }

        // 2. Stationary live sheet: never reads progress.value during animation (0 layout/onPlaced work).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 10.dp)
                .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    translationY = if (settledOpen) 0f else sheetHeightPx + 160f
                    alpha = if (settledOpen || recordLayer) 1f else 0f
                }
                .semantics { if (!settledOpen) hideFromAccessibility() }
                .drawWithContent {
                    if (recordLayer) {
                        cachedSheetLayer.record { this@drawWithContent.drawContent() }
                        hasRecorded = true
                        if (settledOpen) drawLayer(cachedSheetLayer)
                    } else if (settledOpen) {
                        drawContent()
                    }
                }
                .drawBehind {
                    val topBand = 40.dp.toPx()
                    drawRect(
                        color = color,
                        topLeft = Offset(0f, topBand),
                        size = Size(size.width, (size.height - topBand).coerceAtLeast(0f)),
                    )
                }
                .background(color, FastSheetTopShape)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                FastSheetDragHeader(
                    title = title,
                    titleContent = titleContent,
                    grabberColor = cs.onSurfaceVariant.copy(alpha = 0.35f),
                    titleColor = cs.onSurface,
                    navigationIcon = navigationIcon,
                    actions = actions,
                    onDragStart = {
                        if (!currentVisible) return@FastSheetDragHeader
                        isDragging = true
                        scope.launch {
                            recordLayer = true
                            try {
                                withFrameNanos { }
                            } finally {
                                recordLayer = false
                            }
                            if (isDragging && currentVisible && hasRecorded) {
                                animatingSprite = true
                                settledOpen = false
                            }
                        }
                    },
                    onDragDelta = { dragAmount ->
                        if (!currentVisible) return@FastSheetDragHeader
                        val deltaP = -dragAmount / sheetHeightPx.coerceAtLeast(1f)
                        val next = (progress.value + deltaP).coerceIn(0f, 1.02f)
                        scope.launch { progress.snapTo(next) }
                    },
                    onDragFinish = { velY ->
                        isDragging = false
                        if (!currentVisible) return@FastSheetDragHeader
                        if (progress.value < 0.76f || velY > 1400f) {
                            currentDismiss()
                        } else {
                            scope.launch {
                                progress.animateTo(1f, MochiMotionTokens.Present)
                                animatingSprite = false
                                if (currentVisible) settledOpen = true
                            }
                        }
                    },
                )
                content()
            }
        }

        // 3. Zero-child Offscreen GPU sprite: pure GPU texture blit during 120Hz open/close spring!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 10.dp)
                .graphicsLayer {
                    val p = progress.value
                    translationY = ((1f - p) * sheetHeightPx).roundToInt().toFloat()
                    alpha = if (animatingSprite && hasRecorded) 1f else 0f
                }
                .drawBehind {
                    if (animatingSprite && hasRecorded) drawLayer(cachedSheetLayer)
                },
        )
    }
}

@Composable
private fun FastSheetDragHeader(
    title: String,
    titleContent: (@Composable () -> Unit)?,
    grabberColor: Color,
    titleColor: Color,
    navigationIcon: (@Composable () -> Unit)?,
    actions: (@Composable () -> Unit)?,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragFinish: (Float) -> Unit,
) {
    val currentStart by rememberUpdatedState(onDragStart)
    val currentDelta by rememberUpdatedState(onDragDelta)
    val currentFinish by rememberUpdatedState(onDragFinish)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                val tracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = {
                        tracker.resetTracking()
                        currentStart()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        currentDelta(dragAmount)
                    },
                    onDragCancel = { currentFinish(0f) },
                    onDragEnd = { currentFinish(tracker.calculateVelocity().y) },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .width(36.dp)
                .height(5.dp)
                .background(grabberColor, MochiCapsule),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp)
                .height(MochiButtonDefaults.BarItemSize),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(MochiButtonDefaults.BarItemSize), contentAlignment = Alignment.CenterStart) {
                navigationIcon?.invoke()
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (titleContent != null) {
                    titleContent()
                } else {
                    Text(
                        text = title,
                        style = MochiTheme.textStyles.navTitle,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(modifier = Modifier.width(MochiButtonDefaults.BarItemSize), contentAlignment = Alignment.CenterEnd) {
                actions?.invoke()
            }
        }
    }
}
