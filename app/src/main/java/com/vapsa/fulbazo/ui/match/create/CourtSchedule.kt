package com.vapsa.fulbazo.ui.match.create

import com.vapsa.fulbazo.domain.model.Court
import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.domain.model.MatchStatus
import java.text.Normalizer
import java.time.LocalDateTime

/**
 * Partido vigente (abierto o lleno) en [courtId] que se cruza con uno nuevo que empieza
 * en [start]. Cada partido dura [Match.DEFAULT_DURATION_MINUTES].
 */
internal fun findCourtConflict(matches: List<Match>, courtId: String, start: LocalDateTime): Match? =
    matches
        .filter { it.courtId == courtId }
        .filter { it.overlaps(start) }
        .minByOrNull { it.dateTime }

/** Losas que ya tienen un partido que se cruza con uno que empieza en [start]. */
internal fun busyCourtIdsAt(matches: List<Match>, start: LocalDateTime): Set<String> =
    matches.filter { it.overlaps(start) }.map { it.courtId }.toSet()

private fun Match.overlaps(start: LocalDateTime): Boolean {
    if (status != MatchStatus.OPEN && status != MatchStatus.FULL) return false
    val end = start.plusMinutes(Match.DEFAULT_DURATION_MINUTES)
    val otherEnd = dateTime.plusMinutes(Match.DEFAULT_DURATION_MINUTES)
    return dateTime.isBefore(end) && start.isBefore(otherEnd)
}

/** Busca sin importar mayúsculas ni tildes en el nombre, la dirección y el distrito. */
internal fun Court.matchesQuery(query: String): Boolean {
    val words = query.normalizedForSearch().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return true
    val haystack = "$name $address $district".normalizedForSearch()
    return words.all { it in haystack }
}

private fun String.normalizedForSearch(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
