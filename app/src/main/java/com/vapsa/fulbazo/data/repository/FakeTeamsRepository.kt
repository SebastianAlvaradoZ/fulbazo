package com.vapsa.fulbazo.data.repository

import com.vapsa.fulbazo.domain.model.SharedTeams
import com.vapsa.fulbazo.domain.repository.TeamsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime

/** Equipos compartidos en memoria para las pruebas. */
class FakeTeamsRepository(
    private val latencyMillis: Long = 300,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
) : TeamsRepository {

    private val teams = MutableStateFlow(emptyMap<String, SharedTeams>())

    /** Para simular un error al guardar. */
    var failNextPublish = false

    override fun observeTeams(matchId: String): Flow<SharedTeams?> = teams.map { it[matchId] }

    override suspend fun publishTeams(matchId: String, teams: SharedTeams): Result<Unit> {
        delay(latencyMillis)
        if (failNextPublish) {
            failNextPublish = false
            return Result.failure(IllegalStateException("Error simulado"))
        }
        this.teams.update { it + (matchId to teams.copy(generatedAt = now())) }
        return Result.success(Unit)
    }
}
