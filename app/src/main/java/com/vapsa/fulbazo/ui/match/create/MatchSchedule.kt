package com.vapsa.fulbazo.ui.match.create

import com.vapsa.fulbazo.domain.model.Match
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Idioma de las fechas que se muestran (español de Perú). */
internal val SCHEDULE_LOCALE: Locale = Locale.forLanguageTag("es-PE")

/** Cuántos días se ofrecen como atajo: hoy, mañana y los 5 siguientes. */
internal const val QUICK_DAYS = 7

/** Horas que se ofrecen como atajo: cada hora de 7:00 a 22:00. */
internal val QUICK_TIMES: List<LocalTime> = (7..22).map { LocalTime.of(it, 0) }

/** Margen mínimo para la hora que se propone por defecto. */
private const val DEFAULT_LEAD_MINUTES = 30L

/** Hora propuesta si hoy y mañana no tienen nada libre entre los atajos. */
private val FALLBACK_TIME: LocalTime = LocalTime.of(18, 0)

/** Estado de una hora en el selector. */
enum class TimeSlotStatus {
    AVAILABLE,

    /** Es hoy y la hora ya pasó. */
    PAST,

    /** La losa elegida ya tiene un partido que se cruza. */
    BUSY,
}

/** Días que se muestran como atajo, empezando por [today]. */
internal fun quickDays(today: LocalDate): List<LocalDate> = (0 until QUICK_DAYS).map { today.plusDays(it.toLong()) }

/** Si se puede elegir [time] el día [date] en la losa [courtId] (o en ninguna todavía). */
internal fun timeSlotStatus(
    date: LocalDate,
    time: LocalTime,
    now: LocalDateTime,
    matches: List<Match>,
    courtId: String?,
): TimeSlotStatus {
    val start = LocalDateTime.of(date, time)
    return when {
        !start.isAfter(now) -> TimeSlotStatus.PAST
        courtId != null && findCourtConflict(matches, courtId, start) != null -> TimeSlotStatus.BUSY
        else -> TimeSlotStatus.AVAILABLE
    }
}

/**
 * Horario que se propone al abrir el formulario: la próxima hora libre de hoy (con al
 * menos media hora de margen) o, si no hay, la primera libre de mañana.
 */
internal fun defaultStart(now: LocalDateTime, matches: List<Match>, courtId: String?): LocalDateTime {
    val earliest = now.plusMinutes(DEFAULT_LEAD_MINUTES)
    val today = now.toLocalDate()
    for (date in listOf(today, today.plusDays(1))) {
        val time = QUICK_TIMES.firstOrNull { time ->
            val start = LocalDateTime.of(date, time)
            !start.isBefore(earliest) && timeSlotStatus(date, time, now, matches, courtId) == TimeSlotStatus.AVAILABLE
        }
        if (time != null) return LocalDateTime.of(date, time)
    }
    return LocalDateTime.of(today.plusDays(1), FALLBACK_TIME)
}

/** Hora de término de un partido que empieza en [start]. */
internal fun matchEnd(start: LocalDateTime): LocalDateTime = start.plusMinutes(Match.DEFAULT_DURATION_MINUTES)

private val longDateFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", SCHEDULE_LOCALE)
private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM", SCHEDULE_LOCALE)
private val weekdayFormatter = DateTimeFormatter.ofPattern("EEE", SCHEDULE_LOCALE)
private val hourFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** "Viernes 5 de diciembre". */
internal fun longDate(date: LocalDate): String = date.format(longDateFormatter).capitalized()

/** "12 ene", para el atajo "Otra fecha". */
internal fun shortDate(date: LocalDate): String = date.format(shortDateFormatter).replace(".", "")

/** "Vie" (sin el punto que agrega Java). */
internal fun shortWeekday(date: LocalDate): String = date.format(weekdayFormatter).replace(".", "").capitalized()

/** "19:00". */
internal fun hourText(time: LocalTime): String = time.format(hourFormatter)

private fun String.capitalized(): String = replaceFirstChar { it.titlecase(SCHEDULE_LOCALE) }
