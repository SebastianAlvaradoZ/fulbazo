package com.vapsa.fulbazo.ui.match.create

import com.vapsa.fulbazo.domain.model.Court
import com.vapsa.fulbazo.domain.model.FriendGroup
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.NewMatch
import com.vapsa.fulbazo.domain.model.PlayerSummary
import java.time.LocalDate
import java.time.LocalTime
import com.vapsa.fulbazo.domain.model.Match
import java.time.LocalDateTime

enum class CreateMatchError {
    COURT_REQUIRED,
    DATE_REQUIRED,
    TIME_REQUIRED,
    DATE_IN_PAST,
    DESCRIPTION_TOO_LONG,

    /** La losa ya tiene un partido que se cruza con este horario. */
    COURT_BUSY,
}

/**
 * Estado del formulario "Crear partido". El usuario actual será el anfitrión.
 */
data class CreateMatchUiState(
    val isLoading: Boolean = true,
    val courts: List<Court> = emptyList(),
    val friends: List<PlayerSummary> = emptyList(),
    val groups: List<FriendGroup> = emptyList(),
    /** Todos los partidos, para saber qué losas están ocupadas y evitar choques de horario. */
    val matches: List<Match> = emptyList(),
    /** Losas ocupadas ahora (se usa en el selector mientras no hay fecha y hora). */
    val occupiedNowIds: Set<String> = emptySet(),
    /** Búsqueda del selector de losa (nombre, dirección o distrito). */
    val courtQuery: String = "",
    /** Distrito elegido en el selector de losa, o `null` para todos. */
    val courtDistrict: String? = null,
    val courtId: String? = null,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val slots: Int = NewMatch.DEFAULT_SLOTS,
    val level: MatchLevel = MatchLevel.ANY,
    val description: String = "",
    val invitedFriendIds: Set<String> = emptySet(),
    val invitedGroupIds: Set<String> = emptySet(),
    val errors: Set<CreateMatchError> = emptySet(),
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val createdMatchId: String? = null,
    /** Hora actual, para saber qué horas de hoy ya pasaron. */
    val now: LocalDateTime = LocalDateTime.now(),
) {
    /** Atajos de días: hoy, mañana y los 5 siguientes. */
    val quickDays: List<LocalDate> get() = quickDays(now.toLocalDate())

    /** La fecha y hora elegidas ya pasaron. */
    val isInPast: Boolean get() = startDateTime?.let { !it.isAfter(now) } ?: false

    /** Si se puede elegir [time] en el día elegido y la losa elegida. */
    fun timeStatus(time: LocalTime): TimeSlotStatus =
        date?.let { timeSlotStatus(it, time, now, matches, courtId) } ?: TimeSlotStatus.AVAILABLE

    val selectedCourt: Court? get() = courts.firstOrNull { it.id == courtId }

    /** Inicio del partido, cuando ya se eligieron fecha y hora. */
    val startDateTime: LocalDateTime?
        get() = if (date != null && time != null) LocalDateTime.of(date, time) else null

    /** Partido que ya ocupa la losa elegida en ese horario (no se puede crear otro encima). */
    val courtConflict: Match?
        get() {
            val id = courtId ?: return null
            val start = startDateTime ?: return null
            return findCourtConflict(matches, id, start)
        }

    /**
     * Losas en rojo en el selector: las que chocan con la fecha y hora elegidas o, si
     * todavía no hay horario, las ocupadas ahora.
     */
    val busyCourtIds: Set<String>
        get() = startDateTime?.let { busyCourtIdsAt(matches, it) } ?: occupiedNowIds

    /** Distritos que tienen losas, en orden alfabético. */
    val districts: List<String>
        get() = courts.map { it.district }.filter { it.isNotBlank() }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)

    /** Losas que muestra el selector según el distrito y la búsqueda; las libres primero. */
    val pickerCourts: List<Court>
        get() = courts
            .filter { courtDistrict == null || it.district == courtDistrict }
            .filter { it.matchesQuery(courtQuery) }
            .sortedWith(compareBy<Court> { it.id in busyCourtIds }.thenBy { it.name.lowercase() })

    val canDecreaseSlots: Boolean get() = slots > NewMatch.MIN_SLOTS
    val canIncreaseSlots: Boolean get() = slots < NewMatch.MAX_SLOTS

    /** Jugadores que recibirán invitación: amigos elegidos más miembros de los grupos. */
    val inviteeIds: Set<String>
        get() = invitedFriendIds + groups
            .filter { it.id in invitedGroupIds }
            .flatMap { it.memberIds }
}
