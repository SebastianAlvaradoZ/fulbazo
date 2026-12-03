package com.vapsa.fulbazo.data.repository

import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.domain.model.NewMatch
import com.vapsa.fulbazo.domain.repository.MatchRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/**
 * Partidos en memoria, con algunos de ejemplo creados por jugadores de prueba.
 * Se reemplazará por Firestore.
 */
class FakeMatchRepository(
    private val latencyMillis: Long = 600,
    today: LocalDate = LocalDate.now(),
) : MatchRepository {

    private val matches = MutableStateFlow(
        listOf(
            Match(
                id = SEED_MATCH_ID,
                courtId = "losa-umacollo",
                hostId = "carlos",
                dateTime = today.plusDays(1).atTime(LocalTime.of(19, 0)),
                slots = 10,
                level = MatchLevel.INTERMEDIATE,
                status = MatchStatus.OPEN,
                playerIds = listOf("carlos", "maria", "pedro"),
                description = "Pichanga de 5 contra 5, traer polo blanco y oscuro.",
            ),
            Match(
                id = "match-cayma",
                courtId = "losa-cayma",
                hostId = "valeria",
                dateTime = today.plusDays(2).atTime(LocalTime.of(17, 30)),
                slots = 12,
                level = MatchLevel.ANY,
                status = MatchStatus.OPEN,
                playerIds = listOf("valeria", "rodrigo"),
            ),
            Match(
                id = "match-melgar",
                courtId = "losa-melgar",
                hostId = "jose",
                dateTime = today.plusDays(3).atTime(LocalTime.of(8, 0)),
                slots = 8,
                level = MatchLevel.ADVANCED,
                status = MatchStatus.OPEN,
                playerIds = listOf("jose"),
                description = "Partido temprano, nivel competitivo.",
            ),
            // Partidos ya jugados en los que participó el usuario de prueba "demo".
            Match(
                id = "match-past-selva",
                courtId = "losa-selva-alegre",
                hostId = "maria",
                dateTime = today.minusDays(2).atTime(LocalTime.of(18, 0)),
                slots = 10,
                level = MatchLevel.ANY,
                status = MatchStatus.FINISHED,
                playerIds = listOf("maria", "demo", "carlos", "valeria"),
            ),
            Match(
                id = "match-past-sachaca",
                courtId = "losa-sachaca",
                hostId = "demo",
                dateTime = today.minusDays(6).atTime(LocalTime.of(20, 0)),
                slots = 8,
                level = MatchLevel.INTERMEDIATE,
                status = MatchStatus.FINISHED,
                playerIds = listOf("demo", "carlos", "jose", "pedro"),
            ),
            Match(
                id = "match-past-paucarpata",
                courtId = "losa-paucarpata",
                hostId = "carlos",
                dateTime = today.minusDays(10).atTime(LocalTime.of(16, 0)),
                slots = 12,
                level = MatchLevel.BEGINNER,
                status = MatchStatus.FINISHED,
                playerIds = listOf("carlos", "demo", "rodrigo"),
            ),
        ),
    )

    override fun observeMatches(): Flow<List<Match>> = matches.asStateFlow()

    override suspend fun createMatch(hostId: String, newMatch: NewMatch): Result<Match> {
        delay(latencyMillis)
        val match = Match(
            id = UUID.randomUUID().toString(),
            courtId = newMatch.courtId,
            hostId = hostId,
            dateTime = newMatch.dateTime,
            slots = newMatch.slots,
            level = newMatch.level,
            status = MatchStatus.OPEN,
            playerIds = listOf(hostId),
            description = newMatch.description,
        )
        matches.update { it + match }
        return Result.success(match)
    }

    override suspend fun joinMatch(matchId: String, userId: String): Result<Unit> {
        delay(latencyMillis)
        val match = matches.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(NoSuchElementException("El partido no existe"))
        if (userId in match.playerIds) return Result.success(Unit)
        if (match.spotsLeft == 0) return Result.failure(com.vapsa.fulbazo.domain.repository.MatchFullException())

        matches.update { list ->
            list.map {
                if (it.id != matchId) {
                    it
                } else {
                    val players = it.playerIds + userId
                    it.copy(
                        playerIds = players,
                        status = if (players.size >= it.slots) MatchStatus.FULL else it.status,
                    )
                }
            }
        }
        return Result.success(Unit)
    }

    override suspend fun rescheduleMatch(matchId: String, hostId: String, dateTime: LocalDateTime): Result<Unit> =
        updateUpcoming(matchId, hostId) {
            require(dateTime.isAfter(LocalDateTime.now()))
            it.copy(dateTime = dateTime)
        }

    override suspend fun cancelMatch(matchId: String, hostId: String): Result<Unit> =
        updateUpcoming(matchId, hostId) { it.copy(status = MatchStatus.CANCELLED) }

    override suspend fun finishMatch(matchId: String, hostId: String): Result<Unit> = runCatching {
        matches.update { list ->
            val match = list.first { it.id == matchId }
            check(match.hostId == hostId && match.canBeFinishedAt(LocalDateTime.now()))
            list.map { if (it.id == matchId) it.copy(status = MatchStatus.FINISHED) else it }
        }
    }

    override suspend fun startMatchNow(matchId: String, hostId: String): Result<Unit> = runCatching {
        matches.update { list ->
            val match = list.first { it.id == matchId }
            val now = LocalDateTime.now()
            check(match.hostId == hostId && match.canStartEarlyAt(now))
            list.map {
                if (it.id == matchId) it.copy(dateTime = now, startedAt = now, scheduledDateTime = match.dateTime) else it
            }
        }
    }

    override suspend fun updateDescription(matchId: String, hostId: String, description: String): Result<Unit> =
        updateUpcoming(matchId, hostId) { it.copy(description = description.trim().take(NewMatch.MAX_DESCRIPTION_LENGTH)) }

    private fun updateUpcoming(matchId: String, hostId: String, transform: (Match) -> Match): Result<Unit> =
        runCatching {
            matches.update { list ->
                val match = list.first { it.id == matchId }
                check(match.hostId == hostId && match.canJoin(LocalDateTime.now()))
                list.map { if (it.id == matchId) transform(it) else it }
            }
        }

    override suspend fun leaveMatch(matchId: String, userId: String): Result<Unit> {
        delay(latencyMillis)
        val match = matches.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(NoSuchElementException("El partido no existe"))
        if (match.hostId == userId) {
            return Result.failure(IllegalStateException("El anfitrión no puede salir de su partido"))
        }
        matches.update { list ->
            list.map {
                if (it.id != matchId) {
                    it
                } else {
                    // Al liberarse un cupo, un partido lleno vuelve a estar abierto.
                    it.copy(
                        playerIds = it.playerIds - userId,
                        status = if (it.status == MatchStatus.FULL) MatchStatus.OPEN else it.status,
                    )
                }
            }
        }
        return Result.success(Unit)
    }

    companion object {
        /** Partido de ejemplo al que el simulador invita al usuario. */
        const val SEED_MATCH_ID = "match-umacollo"

        /** Útil en tests para crear fechas futuras. */
        fun inDays(days: Long, hour: Int = 18): LocalDateTime =
            LocalDate.now().plusDays(days).atTime(hour, 0)
    }
}
