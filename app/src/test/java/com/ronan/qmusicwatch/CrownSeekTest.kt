package com.ronan.qmusicwatch

import com.ronan.qmusicwatch.playback.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class CrownSeekTest {
    @Test fun fastTurnsDoubleTheThirdAcceptedDetentButKeepTheCadenceCap() {
        val slow = CrownSeekSteps()
        assertEquals(1, slow.offer(24f, 0))
        assertEquals(1, slow.offer(24f, 400))
        assertEquals(1, slow.offer(24f, 800))
        val fast = CrownSeekSteps()
        assertEquals(1, fast.offer(24f, 0))
        assertEquals(0, fast.offer(24f, 30))
        assertEquals(0, fast.offer(24f, 60))
        assertEquals(1, fast.offer(24f, 220))
        assertEquals(0, fast.offer(300f, 240))
        assertEquals(2, fast.offer(300f, 440))
        assertEquals(0, fast.offer(Float.NaN, 70))
        assertEquals(0, fast.offer(1f, 90))
        assertEquals(1, fast.offer(24f, 1000))
        assertEquals(5000L, CROWN_SEEK_STEP_MS)
        assertEquals(2000L, CROWN_SEEK_IDLE_MS)
    }

    @Test fun bounceDoesNotReverseProgressButDeliberateReversalDoes() {
        val steps = CrownSeekSteps()
        assertEquals(1, steps.offer(24f, 0))
        assertEquals(0, steps.offer(-24f, 40))
        assertEquals(0, steps.offer(24f, 70))
        assertEquals(0, steps.offer(-24f, 100))
        assertEquals(-1, steps.offer(-24f, 160))
        assertEquals(0, steps.offer(-24f, 190))
        assertEquals(-1, steps.offer(-24f, 380))
    }

    private class Engine {
        var track = "a"; var position = 10_000L; var duration = 60_000L
        var playing = true; var ready = true; var pauses = 0; var resumes = 0; var pauseGeneration = 0L
        val seeks = mutableListOf<Long>()
        fun controller(scope: CoroutineScope, idle: Long = 70L) = CrownSeekController(scope,
            snapshot = { SeekPlayback(track, position, duration, playing, ready, pauseGeneration) },
            pause = { pauses++; pauseGeneration++; playing = false; ready = false },
            seek = { seeks += it; position = it },
            resume = { resumes++; ready = true }, idleMs = idle)
    }

    @Test fun rotationPausesOnceAndOnlyCommitsAfterTheLastIdleWindow() = runBlocking {
        val engine = Engine(); val controller = engine.controller(this)
        assertTrue(controller.offer("a", 24f, 0))
        assertEquals(15_000L, controller.preview.value!!.targetMs)
        assertFalse(engine.playing); assertEquals(1, engine.pauses)
        delay(40)
        controller.offer("a", 24f, 400)
        delay(40)
        assertTrue(engine.seeks.isEmpty())
        assertEquals(20_000L, controller.preview.value!!.targetMs)
        withTimeout(1500) { while (engine.seeks.isEmpty()) delay(5) }
        assertEquals(listOf(20_000L), engine.seeks)
        assertEquals(1, engine.resumes)
        assertTrue(controller.preview.value!!.committing)
        controller.observePlayback("a", false)
        assertNotNull(controller.preview.value)
        controller.observePlayback("a", true)
        assertNull(controller.preview.value)
    }

    @Test fun boundsAndInitiallyPausedPlaybackArePreserved() = runBlocking {
        val engine = Engine().apply { playing = false; ready = false; position = 59_000 }
        val controller = engine.controller(this)
        controller.offer("a", 24f, 0)
        assertEquals(60_000L, controller.preview.value!!.targetMs)
        controller.finish()
        assertEquals(listOf(60_000L), engine.seeks)
        assertEquals(0, engine.resumes)
        engine.position = 1_000
        controller.offer("a", -24f, 600)
        assertEquals(0L, controller.preview.value!!.targetMs)
        controller.finish()
        assertEquals(0L, engine.position)
        assertNull(controller.preview.value)
    }

    @Test fun trackChangesAndCancellationCannotSeekOrResumeTheNextSong() = runBlocking {
        val engine = Engine(); val controller = engine.controller(this, 30)
        controller.offer("a", 24f, 0)
        engine.track = "b"
        delay(60)
        assertTrue(engine.seeks.isEmpty()); assertEquals(0, engine.resumes)
        assertNull(controller.preview.value)
        controller.offer("b", 24f, 500)
        controller.cancel()
        delay(60)
        assertTrue(engine.seeks.isEmpty()); assertEquals(0, engine.resumes)
    }

    @Test fun anotherTurnDuringRebufferingPausesAndRestartsThePreview() = runBlocking {
        val engine = Engine(); val controller = engine.controller(this)
        controller.offer("a", 24f, 0); controller.finish()
        assertEquals(1, engine.resumes)
        controller.offer("a", 24f, 800)
        assertFalse(engine.ready); assertEquals(2, engine.pauses)
        assertFalse(controller.preview.value!!.committing)
        controller.finish()
        assertEquals(listOf(15_000L, 20_000L), engine.seeks)
        assertEquals(2, engine.resumes)
        controller.observePlayback("a", true)
    }
    @Test fun aLaterPauseSuchAsTheSleepTimerCannotBeUndoneByIdleResume() = runBlocking {
        val engine = Engine(); val controller = engine.controller(this, 30)
        controller.offer("a", 24f, 0)
        engine.pauseGeneration++
        delay(60)
        assertEquals(0, engine.resumes)
        assertTrue(engine.seeks.isEmpty())
        assertNull(controller.preview.value)
    }

    @Test fun densePacketsCannotSkipAnEntireSongInAFewTurns() = runBlocking {
        val engine = Engine(); val controller = engine.controller(this)
        for (t in 0L..1000L step 10L) controller.offer("a", 500f, t)
        assertEquals(50_000L, controller.preview.value!!.targetMs)
        assertTrue(engine.seeks.isEmpty())
        controller.cancel()
    }

    @Test fun accelerationIsSymmetricAndResetsAfterPauseReversalAndCancellation() {
        val steps = CrownSeekSteps()
        for (d in listOf(1, -1)) {
            val p = d * 24f
            steps.clear()
            assertEquals(listOf(d, d, 2*d, 2*d), listOf(0L, 240L, 520L, 880L).map { steps.offer(p, it) })
            assertEquals(d, steps.offer(p, 1241))
            assertEquals(d, steps.offer(p, 1490))
            assertEquals(-d, steps.offer(-p, 1740))
            assertEquals(-d, steps.offer(-p, 2000))
            assertEquals(-2*d, steps.offer(-p, 2260))
        }
    }

    @Test fun denseSignalsOnlyVibrateOnAcceptedStepsAndCommitJustOnce() = runBlocking {
        val engine = Engine()
        val controller = engine.controller(this)
        assertTrue(controller.offer("a", 24f, 0))
        assertFalse(controller.offer("a", 24f, 200))
        assertTrue(controller.offer("a", 24f, 400))
        assertFalse(controller.offer("a", 24f, 600))
        assertTrue(controller.offer("a", 24f, 800))
        assertEquals(30_000L, controller.preview.value!!.targetMs)
        controller.finish()
        assertEquals(listOf(30_000L), engine.seeks)
        assertEquals(1, engine.resumes)
        controller.observePlayback("a", true)
    }
}
