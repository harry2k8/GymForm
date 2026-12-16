package com.gymform.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Tracks rest duration between the end of the previous set and the start of the next set.
 */
class RestTimer(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _isResting = MutableStateFlow(false)
    val isResting: StateFlow<Boolean> = _isResting.asStateFlow()

    private val _restSeconds = MutableStateFlow(0L)
    val restSeconds: StateFlow<Long> = _restSeconds.asStateFlow()

    private var restStartedAtMs: Long? = null
    private var tickerJob: Job? = null

    /**
     * Marks the end of a set and begins counting rest time.
     */
    fun startRest(scope: CoroutineScope? = null, endedAtMs: Long = clockMs()) {
        restStartedAtMs = endedAtMs
        _isResting.value = true
        _restSeconds.value = 0L

        tickerJob?.cancel()
        if (scope != null) {
            tickerJob = scope.launch {
                while (_isResting.value) {
                    val started = restStartedAtMs ?: break
                    _restSeconds.value = ((clockMs() - started) / 1000L).coerceAtLeast(0L)
                    delay(500L)
                }
            }
        }
    }

    /**
     * Stops the rest timer when the first rep of the next set starts and returns elapsed rest seconds.
     */
    fun stopOnNextSetStart(startedAtMs: Long = clockMs()): Long {
        tickerJob?.cancel()
        tickerJob = null
        val start = restStartedAtMs
        _isResting.value = false
        val elapsed = if (start != null) {
            ((startedAtMs - start) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }
        restStartedAtMs = null
        _restSeconds.value = elapsed
        return elapsed
    }

    fun reset() {
        tickerJob?.cancel()
        tickerJob = null
        restStartedAtMs = null
        _isResting.value = false
        _restSeconds.value = 0L
    }
}
