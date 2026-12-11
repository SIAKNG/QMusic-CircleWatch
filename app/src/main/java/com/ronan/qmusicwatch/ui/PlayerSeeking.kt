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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal const val PLAYER_QUEUE_PAGE = 0
internal const val PLAYER_CONTROLS_PAGE = 1
internal const val PLAYER_LYRICS_PAGE = 2

@Composable internal fun rememberPlayerPagerState(initialContentPage: Int = 0): PagerState =
    rememberPagerState(initialPage = (initialContentPage + 1).coerceIn(1, 2)) { 3 }

@Composable internal fun WatchPlayerPager(
    state: PagerState, enabled: Boolean, modifier: Modifier = Modifier,
    content: @Composable PagerScope.(Int) -> Unit,
) = HorizontalPager(state = state, modifier = modifier.testTag("player-pages"), userScrollEnabled = enabled, pageContent = content)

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
