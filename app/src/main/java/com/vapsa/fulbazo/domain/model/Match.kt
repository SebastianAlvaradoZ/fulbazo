package com.vapsa.fulbazo.domain.model

import java.time.LocalDateTime

/** Nivel de juego que busca el anfitrión. */
enum class MatchLevel {
    ANY,
    BEGINNER,
    INTERMEDIATE,
    ADVANCED,
}

enum class MatchStatus {
    OPEN,
    FULL,
    CANCELLED,
    FINISHED,
}

/**
 * Partido creado por un anfitrión en una losa.
 * El anfitrión siempre está incluido en [playerIds].
 */
data class Match(
    val id: String,
    val courtId: String,
    val hostId: String,
    val dateTime: LocalDateTime,
    val slots: Int,
    val level: MatchLevel,
    val status: MatchStatus,
    val playerIds: List<String>,
    val description: String = "",
    /** Cuándo lo empezó el anfitrión si lo inició antes de la hora; `null` si no. */
    val startedAt: LocalDateTime? = null,
    /** Hora que tenía programada antes de iniciarlo antes de tiempo. */
    val scheduledDateTime: LocalDateTime? = null,
) {
    fun canJoin(now: LocalDateTime): Boolean =
        status in setOf(MatchStatus.OPEN, MatchStatus.FULL) && dateTime.isAfter(now)

    fun isFinishedAt(now: LocalDateTime): Boolean =
        status == MatchStatus.FINISHED ||
            (status != MatchStatus.CANCELLED && !dateTime.plusMinutes(DEFAULT_DURATION_MINUTES).isAfter(now))

    /** Ya empezó y sigue abierto: el anfitrión puede finalizarlo sin esperar los 90 minutos. */
    fun canBeFinishedAt(now: LocalDateTime): Boolean =
        status in setOf(MatchStatus.OPEN, MatchStatus.FULL) && (startedAt != null || !dateTime.isAfter(now))

    /**
     * Todavía no empieza, pero falta poco ([EARLY_START_WINDOW_HOURS] horas como mucho):
     * el anfitrión lo puede iniciar ya si todos llegaron antes.
     */
    fun canStartEarlyAt(now: LocalDateTime): Boolean =
        status in setOf(MatchStatus.OPEN, MatchStatus.FULL) &&
            dateTime.isAfter(now) &&
            !dateTime.isAfter(now.plusHours(EARLY_START_WINDOW_HOURS))

    val spotsLeft: Int get() = (slots - playerIds.size).coerceAtLeast(0)

    companion object {
        const val DEFAULT_DURATION_MINUTES = 90L

        /** Con cuánta anticipación se puede iniciar un partido antes de su hora. */
        const val EARLY_START_WINDOW_HOURS = 3L
    }
}

/** Datos para crear un partido. */
data class NewMatch(
    val courtId: String,
    val dateTime: LocalDateTime,
    val slots: Int,
    val level: MatchLevel,
    val description: String = "",
) {
    companion object {
        const val MIN_SLOTS = 2
        const val MAX_SLOTS = 22
        const val DEFAULT_SLOTS = 10
        const val MAX_DESCRIPTION_LENGTH = 200
    }
}
