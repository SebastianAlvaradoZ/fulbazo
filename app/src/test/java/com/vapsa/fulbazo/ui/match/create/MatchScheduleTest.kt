package com.vapsa.fulbazo.ui.match.create

import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.MatchStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class MatchScheduleTest {

    private val today = LocalDate.of(2026, 12, 4) // viernes
    private val now = today.atTime(17, 40)

    private fun match(courtId: String, start: LocalDateTime, status: MatchStatus = MatchStatus.OPEN) = Match(
        id = "m-$courtId-$start",
        courtId = courtId,
        hostId = "carlos",
        dateTime = start,
        slots = 10,
        level = MatchLevel.ANY,
        status = status,
        playerIds = listOf("carlos"),
    )

    @Test
    fun quickDays_areTodayAndTheNextSixDays() {
        val days = quickDays(today)
        assertEquals(7, days.size)
        assertEquals(today, days.first())
        assertEquals(today.plusDays(6), days.last())
    }

    @Test
    fun hoursThatAlreadyPassedToday_arePast_butNotTomorrow() {
        assertEquals(TimeSlotStatus.PAST, timeSlotStatus(today, LocalTime.of(17, 0), now, emptyList(), null))
        assertEquals(TimeSlotStatus.AVAILABLE, timeSlotStatus(today, LocalTime.of(18, 0), now, emptyList(), null))
        assertEquals(TimeSlotStatus.AVAILABLE, timeSlotStatus(today.plusDays(1), LocalTime.of(8, 0), now, emptyList(), null))
    }

    @Test
    fun hoursThatOverlapAMatchOnTheCourt_areBusy() {
        // Partido de 19:00 a 20:30: chocan las 18:00, 19:00 y 20:00; las 21:00 quedan libres.
        val matches = listOf(match("losa-cayma", today.atTime(19, 0)))
        val status = { hour: Int -> timeSlotStatus(today, LocalTime.of(hour, 0), now, matches, "losa-cayma") }
        assertEquals(TimeSlotStatus.BUSY, status(18))
        assertEquals(TimeSlotStatus.BUSY, status(19))
        assertEquals(TimeSlotStatus.BUSY, status(20))
        assertEquals(TimeSlotStatus.AVAILABLE, status(21))
        // Otra losa o un partido cancelado no bloquean.
        assertEquals(TimeSlotStatus.AVAILABLE, timeSlotStatus(today, LocalTime.of(19, 0), now, matches, "losa-sachaca"))
        val cancelled = listOf(match("losa-cayma", today.atTime(19, 0), MatchStatus.CANCELLED))
        assertEquals(TimeSlotStatus.AVAILABLE, timeSlotStatus(today, LocalTime.of(19, 0), now, cancelled, "losa-cayma"))
    }

    @Test
    fun defaultStart_isTheNextFreeHour_withHalfAnHourOfMargin() {
        // 17:40 → las 18:00 quedan a 20 min, así que se propone las 19:00.
        assertEquals(today.atTime(19, 0), defaultStart(now, emptyList(), null))
        // Si la losa está ocupada de 19:30 a 21:00, se salta a las 21:00.
        val matches = listOf(match("losa-cayma", today.atTime(19, 30)))
        assertEquals(today.atTime(21, 0), defaultStart(now, matches, "losa-cayma"))
    }

    @Test
    fun defaultStart_movesToTomorrow_whenTodayIsOver() {
        assertEquals(today.plusDays(1).atTime(7, 0), defaultStart(today.atTime(22, 10), emptyList(), null))
    }

    @Test
    fun summaryTexts_areInSpanish() {
        assertEquals("Viernes 4 de diciembre", longDate(today))
        assertEquals("Vie", shortWeekday(today))
        assertEquals("Sáb", shortWeekday(today.plusDays(1)))
        assertEquals("19:00", hourText(LocalTime.of(19, 0)))
        assertEquals(LocalTime.of(20, 30), matchEnd(today.atTime(19, 0)).toLocalTime())
    }
}
