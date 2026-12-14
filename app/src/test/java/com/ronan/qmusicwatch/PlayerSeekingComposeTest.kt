package com.ronan.qmusicwatch

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.ronan.qmusicwatch.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w233dp-h233dp-round-xhdpi", application = android.app.Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerSeekingComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun retainedPagesMoveTogetherWithoutAnEmptyGap() {
        compose.setContent {
            val pager = rememberPlayerPagerState()
            WatchPlayerPager(pager, true, Modifier.fillMaxSize(), keepPages = true) { page ->
                Box(Modifier.fillMaxSize().testTag("panel-$page"))
            }
        }
        compose.mainClock.advanceTimeBy(800)
        compose.mainClock.autoAdvance = false
        val pager = compose.onNodeWithTag("player-pages")
        pager.performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(96)
        compose.waitForIdle()
        val from = compose.onNodeWithTag("panel-1").getUnclippedBoundsInRoot()
        val to = compose.onNodeWithTag("panel-2").getUnclippedBoundsInRoot()
        assertTrue("Expected a partial translation, got $from", from.left < 0.dp && from.right > 0.dp)
        assertEquals(from.right.value, to.left.value, 1f)
        compose.mainClock.advanceTimeBy(300)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("panel-2").assertIsDisplayed()
        compose.onNodeWithTag("panel-1").assertIsNotDisplayed()
    }

    @Test fun queueIsOnTheLeftAndLyricsRemainOnTheRightIncludingEdgeSwipes() {
        compose.setContent {
            QMusicWatchTheme(uiSize = "standard", pureBlack = true) {
                val pager = rememberPlayerPagerState()
                WatchPlayerPager(pager, true, Modifier.fillMaxSize(), keepPages = true) { page ->
                    Box(Modifier.fillMaxSize()) { Text(when (page) { PLAYER_QUEUE_PAGE -> "播放列表"; PLAYER_CONTROLS_PAGE -> "播放器"; else -> "歌词" }) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("播放器").assertIsDisplayed()
        compose.onNodeWithTag("player-pages").performTouchInput { swipeRight() }
        compose.onNodeWithText("播放列表").assertIsDisplayed()
        compose.onNodeWithTag("player-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithText("播放器").assertIsDisplayed()
        compose.onNodeWithTag("player-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithText("歌词").assertIsDisplayed()
        compose.onNodeWithTag("player-pages").performTouchInput {
            swipe(center.copy(x = 1f), center.copy(x = center.x * 1.95f), durationMillis = 90)
        }
        compose.onNodeWithText("播放器").assertIsDisplayed()
        compose.onNodeWithTag("player-pages").performTouchInput { swipeRight() }
        compose.onNodeWithText("播放列表").assertIsDisplayed()
    }

    @Test fun seekControlHasARealSelectedStateAndNumericPreviewReplacesThePlayIcon() {
        var selected by mutableStateOf(false)
        var preview by mutableStateOf<String?>(null)
        compose.setContent {
            QMusicWatchTheme(uiSize = "standard", pureBlack = true) {
                Column {
                    Box(Modifier.size(45.dp)) { PlayerSeekToggle(selected, Color.Green) { selected = it } }
                    ExpressivePlayerControls(false, seekTime = preview, progress = .5f, accent = Color.Green,
                        animateShape = false, onPrevious = {}, onPlayPause = {}, onNext = {})
                }
            }
        }
        compose.onNodeWithTag("crown-seek-toggle").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithContentDescription("播放").assertExists()
        compose.runOnIdle { preview = "01:35" }
        compose.onNodeWithTag("player-seek-time", useUnmergedTree = true).assertTextEquals("01:35")
        compose.onNodeWithContentDescription("播放").assertDoesNotExist()
        compose.onNodeWithContentDescription("暂停").assertDoesNotExist()
        compose.runOnIdle { preview = null }
        compose.onNodeWithContentDescription("播放").assertExists()
        compose.onNodeWithTag("crown-seek-toggle").performClick().assertIsOff()
    }
    @Test fun capsuleHintClearlyReportsBothToggleStates() {
        var enabled by mutableStateOf(true)
        compose.setContent {
            QMusicWatchTheme(uiSize = "standard", pureBlack = true) {
                PlayerSeekModeHint(true, enabled)
            }
        }
        compose.onNodeWithText("快进快退功能已开启").assertIsDisplayed()
        compose.runOnIdle { enabled = false }
        compose.onNodeWithText("快进快退功能已关闭").assertIsDisplayed()
        compose.onNodeWithText("快进快退功能已开启").assertDoesNotExist()
    }

}
