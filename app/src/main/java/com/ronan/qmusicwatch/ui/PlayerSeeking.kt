package com.ronan.qmusicwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animate
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs

internal const val PLAYER_QUEUE_PAGE = 0
internal const val PLAYER_CONTROLS_PAGE = 1
internal const val PLAYER_LYRICS_PAGE = 2

@Composable internal fun rememberPlayerPagerState(initialContentPage: Int = 0): PagerState =
    rememberPagerState(initialPage = (initialContentPage + 1).coerceIn(1, 2)) { 3 }

/** Reuse each page's render layer while the pager translates it. Keep the
 * layer live so artwork, playback state and press feedback still update. */
internal fun Modifier.watchPageLayer(pager: PagerState): Modifier = graphicsLayer {
    compositingStrategy = if (pager.isScrollInProgress) CompositingStrategy.Offscreen
        else CompositingStrategy.Auto
}

@Composable internal fun WatchPlayerPager(
    state: PagerState, enabled: Boolean, modifier: Modifier = Modifier,
    keepPages: Boolean = false,
    content: @Composable PagerScope.(Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { 28.dp.toPx() }
    // Keep just the visible rows of the two other pages warm after entry.
    val retained = remember(state, keepPages) { mutableIntStateOf(0) }
    LaunchedEffect(state, keepPages) {
        if (keepPages) {
            delay(480)
            if (state.isScrollInProgress) androidx.compose.runtime.snapshotFlow { state.isScrollInProgress }.first { !it }
            retained.intValue = 2
        }
    }
    // The three retained pages are already measured and placed. During a
    // swipe animate only their translations, then update pager geometry once.
    val shift = remember(state) { mutableFloatStateOf(0f) }
    HorizontalPager(
        state = state,
        beyondViewportPageCount = retained.intValue,
        modifier = modifier.testTag("player-pages").pointerInput(state, enabled, threshold) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val origin = state.settledPage
                var horizontal = false
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    if (!horizontal && maxOf(abs(dx), abs(dy)) > viewConfiguration.touchSlop) {
                        if (abs(dx) <= abs(dy)) break
                        horizontal = true
                    }
                    if (horizontal) change.consume()
                    if (!change.pressed) {
                        if (horizontal && abs(dx) >= threshold) {
                            val step = if (dx > 0f) -1 else 1
                            val target = (origin + step).coerceIn(0, state.pageCount - 1)
                            if (target != origin && state.settledPage == origin) {
                                scope.launch {
                                    val spec = tween<Float>(170, easing = FastOutSlowInEasing)
                                    if (retained.intValue == 0) {
                                        state.animateScrollToPage(target, animationSpec = spec)
                                    } else if (!state.isScrollInProgress) {
                                        state.scroll {
                                            with(state) { updateTargetPage(target) }
                                            try {
                                                animate(0f, -step.toFloat(), animationSpec = spec) { value, _ ->
                                                    shift.floatValue = value
                                                }
                                                with(state) { updateCurrentPage(target) }
                                            } finally {
                                                shift.floatValue = 0f
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        break
                    }
                }
            }
        },
        userScrollEnabled = false,
        pageContent = { page ->
            val pageScope = this
            Box(Modifier.graphicsLayer {
                translationX = shift.floatValue * size.width
                compositingStrategy = if (state.isScrollInProgress) CompositingStrategy.Offscreen
                    else CompositingStrategy.Auto
            }) { pageScope.content(page) }
        },
    )
}

/** Outline/fill states, like the favorite toggle, without duplicating its heart symbol. */
@Composable internal fun PlayerSeekToggle(
    selected: Boolean, accent: Color, modifier: Modifier = Modifier, onToggle: (Boolean) -> Unit,
) {
    Box(modifier.fillMaxHeight().testTag("crown-seek-toggle")
        .semantics { contentDescription = if (selected) "关闭表冠快进快退" else "开启表冠快进快退" }
        .toggleable(selected, role = Role.Checkbox, onValueChange = onToggle), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(19.dp)) {
            val scale = size.width / 24f
            val left = Path().apply { moveTo(2f * scale, 12f * scale); lineTo(9f * scale, 6f * scale); lineTo(9f * scale, 18f * scale); close() }
            val right = Path().apply { moveTo(22f * scale, 12f * scale); lineTo(15f * scale, 6f * scale); lineTo(15f * scale, 18f * scale); close() }
            val color = if (selected) accent else Color.White.copy(alpha = .9f)
            val style = if (selected) Fill else Stroke(1.6f * scale)
            drawPath(left, color, style = style); drawPath(right, color, style = style)
        }
    }
}

@Composable internal fun PlayerSeekTime(text: String) {
    Text(text, modifier = Modifier.testTag("player-seek-time"),
        fontSize = if (text.length > 5) 10.sp else 12.sp, fontWeight = FontWeight.SemiBold,
        maxLines = 1, softWrap = false)
}

internal fun crownSeekModeHint(enabled: Boolean): String =
    if (enabled) "快进快退功能已开启" else "快进快退功能已关闭"

@Composable internal fun PlayerSeekModeHint(visible: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(110)), exit = fadeOut(tween(130))) {
        Surface(shape = CircleShape, color = WatchSurfaceRaised, contentColor = WatchTextPrimary) {
            Text(crownSeekModeHint(enabled), Modifier.widthIn(max = 176.dp).padding(horizontal = 10.dp, vertical = 5.dp),
                fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
    }
}
