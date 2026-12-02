package com.vapsa.fulbazo.domain.model

import java.time.LocalDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchLifecycleTest {
    private val start = LocalDateTime.of(2026, 11, 30, 19, 0)
    private val match = Match("a", "court", "host", start, 10, MatchLevel.ANY, MatchStatus.OPEN, listOf("host"))

    @Test
    fun entryClosesAtKickoffAndRatingsWaitForEnd() {
        assertTrue(match.canJoin(start.minusMinutes(1)))
        assertFalse(match.canJoin(start))
        assertFalse(match.isFinishedAt(start))
        assertFalse(match.isFinishedAt(start.plusMinutes(89)))
        assertTrue(match.isFinishedAt(start.plusMinutes(90)))
    }

    @Test
    fun cancellationNeverQualifiesForRatings() {
        val cancelled = match.copy(status = MatchStatus.CANCELLED)
        assertFalse(cancelled.canJoin(start.minusMinutes(1)))
        assertFalse(cancelled.isFinishedAt(start.plusDays(1)))
        assertTrue(match.copy(status = MatchStatus.FINISHED).isFinishedAt(start.plusMinutes(10)))
    }
}
