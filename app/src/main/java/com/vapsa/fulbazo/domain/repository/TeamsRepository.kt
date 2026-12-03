package com.vapsa.fulbazo.domain.repository

import com.vapsa.fulbazo.domain.model.SharedTeams
import kotlinx.coroutines.flow.Flow

/** Equipos compartidos de cada partido: `partidos/{id}/equipos/actual`. */
interface TeamsRepository {

    /** Equipos que compartió el anfitrión, o `null` si todavía no hay; en tiempo real. */
    fun observeTeams(matchId: String): Flow<SharedTeams?>

    /** Guarda (o reemplaza) los equipos del partido. Solo el anfitrión puede hacerlo. */
    suspend fun publishTeams(matchId: String, teams: SharedTeams): Result<Unit>
}
