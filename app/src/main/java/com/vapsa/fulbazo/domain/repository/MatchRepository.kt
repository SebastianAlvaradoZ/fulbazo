package com.vapsa.fulbazo.domain.repository

import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.domain.model.NewMatch
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow

interface MatchRepository {

    /** Todos los partidos; se vuelve a emitir cada vez que cambian. */
    fun observeMatches(): Flow<List<Match>>

    /** Crea un partido con [hostId] como anfitrión y primer jugador. */
    suspend fun createMatch(hostId: String, newMatch: NewMatch): Result<Match>

    /** Agrega al jugador si hay cupo. Falla si el partido está lleno o no existe. */
    suspend fun joinMatch(matchId: String, userId: String): Result<Unit>

    suspend fun rescheduleMatch(matchId: String, hostId: String, dateTime: LocalDateTime): Result<Unit>

    suspend fun cancelMatch(matchId: String, hostId: String): Result<Unit>

    /**
     * El anfitrión da por terminado su partido (pasa a [com.vapsa.fulbazo.domain.model.MatchStatus.FINISHED]).
     * Solo desde la hora de inicio y si no está cancelado.
     */
    suspend fun finishMatch(matchId: String, hostId: String): Result<Unit>

    /**
     * El anfitrión empieza el partido antes de la hora prevista: la hora de inicio pasa a
     * ser ahora (se guarda la programada) y desde ahí corre como un partido empezado.
     */
    suspend fun startMatchNow(matchId: String, hostId: String): Result<Unit>

    suspend fun updateDescription(matchId: String, hostId: String, description: String): Result<Unit>

    /** Saca al jugador del partido. El anfitrión no puede salir de su propio partido. */
    suspend fun leaveMatch(matchId: String, userId: String): Result<Unit>
}
