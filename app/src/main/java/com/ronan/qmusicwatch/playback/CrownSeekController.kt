package com.ronan.qmusicwatch.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

internal const val CROWN_SEEK_STEP_MS = 5_000L
internal const val CROWN_SEEK_IDLE_MS = 2_000L

internal data class SeekPlayback(
    val trackId: String, val positionMs: Long, val durationMs: Long,
    val playing: Boolean, val playWhenReady: Boolean, val pauseGeneration: Long = 0L,
)

internal data class CrownSeekPreview(
    val trackId: String, val targetMs: Long, val durationMs: Long, val committing: Boolean = false,
)

/** Bound event bursts and reject a single opposite-direction bounce. No seek inertia. */
internal class CrownSeekSteps {
    private var direction = 0
    private var acceptedAt: Long? = null
    private var reverseAt: Long? = null

    fun offer(pixels: Float, now: Long): Int {
        if (!pixels.isFinite() || abs(pixels) < 5f) return 0
        val elapsed = acceptedAt?.let { now - it }
        if (elapsed != null && elapsed < 24L) return 0
        val next = if (pixels > 0) 1 else -1
        val reversing = direction != 0 && next != direction
        if (reversing && elapsed != null && elapsed < 140L) {
            val started = reverseAt
            if (started == null) { reverseAt = now; return 0 }
            if (now - started < 24L) return 0
        } else if (!reversing) reverseAt = null
        val speed = when {
            reversing || elapsed == null || elapsed > 160L -> 1
            elapsed <= 55L -> 3
            elapsed <= 100L -> 2
            else -> 1
        }
        val magnitude = (abs(pixels) / 48f).toInt().coerceIn(1, 4)
        direction = next; acceptedAt = now; reverseAt = null
        return next * maxOf(speed, magnitude)
    }

    fun clear() { direction = 0; acceptedAt = null; reverseAt = null }
}

/** Preview without decoding on every detent; commit only after the idle interval. */
internal class CrownSeekController(
    private val scope: CoroutineScope,
    private val snapshot: () -> SeekPlayback,
    private val pause: () -> Unit,
    private val seek: (Long) -> Unit,
    private val resume: () -> Unit,
    private val idleMs: Long = CROWN_SEEK_IDLE_MS,
) {
    private val steps = CrownSeekSteps()
    private val _preview = MutableStateFlow<CrownSeekPreview?>(null)
    val preview = _preview.asStateFlow()
    private var idleJob: Job? = null
    private var resumeAfterSeek = false
    private var pauseGeneration = 0L

    fun offer(trackId: String, pixels: Float, timeMs: Long): Boolean {
        if (!pixels.isFinite() || abs(pixels) < 5f) return false
        val current = snapshot()
        if (current.trackId != trackId || current.durationMs <= 0) { cancel(); return false }
        if (_preview.value != null && current.pauseGeneration != pauseGeneration) cancel()
        val previous = _preview.value?.takeIf { it.trackId == trackId }
        val segments = steps.offer(pixels, timeMs)
        if (previous == null && segments == 0) return false
        if (previous == null) resumeAfterSeek = current.playing || current.playWhenReady
        if (previous == null || previous.committing) { pause(); pauseGeneration = snapshot().pauseGeneration }
        val target = ((previous?.targetMs ?: current.positionMs) + segments * CROWN_SEEK_STEP_MS)
            .coerceIn(0L, current.durationMs)
        _preview.value = CrownSeekPreview(trackId, target, current.durationMs)
        idleJob?.cancel()
        idleJob = scope.launch { delay(idleMs); idleJob = null; finish() }
        return true
    }

    fun finish() {
        idleJob?.cancel(); idleJob = null
        val pending = _preview.value ?: return
        if (pending.committing) return
        val current = snapshot()
        if (current.trackId != pending.trackId || current.durationMs <= 0 || current.pauseGeneration != pauseGeneration) { cancel(); return }
        val target = pending.targetMs.coerceIn(0L, current.durationMs)
        _preview.value = pending.copy(targetMs = target, committing = true)
        seek(target)
        if (resumeAfterSeek) resume() else cancel()
    }

    /** Keep the numeric display until audio really resumes, including rebuffering. */
    fun observePlayback(trackId: String, playing: Boolean) {
        val pending = _preview.value ?: return
        if (pending.trackId != trackId || snapshot().pauseGeneration != pauseGeneration || pending.committing && playing) cancel()
    }

    fun cancel() {
        idleJob?.cancel(); idleJob = null
        _preview.value = null; resumeAfterSeek = false; steps.clear()
    }
}
