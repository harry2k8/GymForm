package com.gymform.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTimerTest {

    @Test
    fun restTimer_measuresExactElapsedRestSeconds() {
        var now = 10_000L
        val timer = RestTimer(clockMs = { now })

        timer.startRest(endedAtMs = now)
        assertTrue(timer.isResting.value)

        now = 72_500L
        val restSec = timer.stopOnNextSetStart(startedAtMs = now)
        assertFalse(timer.isResting.value)
        assertEquals(62L, restSec)
        assertEquals(62L, timer.restSeconds.value)

        timer.reset()
        assertEquals(0L, timer.restSeconds.value)
    }
}
