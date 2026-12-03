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

    @Test
    fun startingEarly_isOnlyPossibleShortlyBeforeKickoff() {
        assertTrue(match.canStartEarlyAt(start.minusHours(3)))
        assertTrue(match.canStartEarlyAt(start.minusMinutes(1)))
        assertFalse(match.canStartEarlyAt(start.minusHours(3).minusMinutes(1)))
        assertFalse(match.canStartEarlyAt(start))
        assertFalse(match.copy(status = MatchStatus.CANCELLED).canStartEarlyAt(start.minusMinutes(30)))
        assertFalse(match.copy(status = MatchStatus.FINISHED).canStartEarlyAt(start.minusMinutes(30)))
    }

    @Test
    fun aMatchStartedEarly_canBeFinished_andLasts90MinutesFromTheRealStart() {
        val realStart = start.minusMinutes(40)
        val started = match.copy(dateTime = realStart, startedAt = realStart, scheduledDateTime = start)
        assertTrue(started.canBeFinishedAt(realStart))
        assertFalse(started.canJoin(realStart.plusMinutes(1)))
        assertFalse(started.isFinishedAt(realStart.plusMinutes(89)))
        assertTrue(started.isFinishedAt(realStart.plusMinutes(90)))
    }
}
