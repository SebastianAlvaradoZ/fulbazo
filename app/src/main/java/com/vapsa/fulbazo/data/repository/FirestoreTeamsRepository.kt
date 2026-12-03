package com.vapsa.fulbazo.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.vapsa.fulbazo.data.remote.Collections
import com.vapsa.fulbazo.data.remote.FirestoreWriter
import com.vapsa.fulbazo.data.remote.snapshotFlow
import com.vapsa.fulbazo.data.remote.toLocalDateTime
import com.vapsa.fulbazo.domain.model.SharedTeams
import com.vapsa.fulbazo.domain.model.TeamMember
import com.vapsa.fulbazo.domain.repository.TeamsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Equipos en `partidos/{partidoId}/equipos/actual`. Las reglas de Firestore dejan
 * escribir solo al anfitrión y leer solo a los jugadores del partido.
 */
@Singleton
class FirestoreTeamsRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val writer: FirestoreWriter,
) : TeamsRepository {

    private fun document(matchId: String) = firestore.collection(Collections.MATCHES).document(matchId)
        .collection(Collections.TEAMS).document(CURRENT_DOC)

    override fun observeTeams(matchId: String): Flow<SharedTeams?> =
        document(matchId).snapshotFlow()
            .map { it.toSharedTeams() }
            // Si no es jugador del partido, las reglas niegan la lectura: no hay equipos que mostrar.
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "No se pudieron leer los equipos", error)
                emit(null)
            }

    override suspend fun publishTeams(matchId: String, teams: SharedTeams): Result<Unit> = writer.write(TAG) {
        document(matchId).set(
            mapOf(
                FIELD_TEAM_A to teams.teamA.map { it.toMap() },
                FIELD_TEAM_B to teams.teamB.map { it.toMap() },
                FIELD_EXPLANATION to teams.explanation.take(MAX_EXPLANATION),
                FIELD_BY_AI to teams.generatedByAi,
                FIELD_GENERATED_AT to FieldValue.serverTimestamp(),
            ),
        ).await()
        Unit
    }

    private fun TeamMember.toMap() = mapOf(FIELD_ID to id, FIELD_NICKNAME to nickname, FIELD_GOALKEEPER to isGoalkeeper)

    private fun DocumentSnapshot.toSharedTeams(): SharedTeams? {
        if (!exists()) return null
        return SharedTeams(
            teamA = members(FIELD_TEAM_A),
            teamB = members(FIELD_TEAM_B),
            explanation = getString(FIELD_EXPLANATION).orEmpty(),
            generatedByAi = getBoolean(FIELD_BY_AI) ?: false,
            generatedAt = getTimestamp(FIELD_GENERATED_AT, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toLocalDateTime(),
        )
    }

    private fun DocumentSnapshot.members(field: String): List<TeamMember> =
        (get(field) as? List<*>).orEmpty().mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            TeamMember(
                id = map[FIELD_ID] as? String ?: return@mapNotNull null,
                nickname = map[FIELD_NICKNAME] as? String ?: "",
                isGoalkeeper = map[FIELD_GOALKEEPER] as? Boolean ?: false,
            )
        }

    private companion object {
        const val TAG = "FirestoreTeams"
        const val CURRENT_DOC = "actual"
        const val FIELD_TEAM_A = "equipoA"
        const val FIELD_TEAM_B = "equipoB"
        const val FIELD_EXPLANATION = "explicacion"
        const val FIELD_BY_AI = "generadoPorIa"
        const val FIELD_GENERATED_AT = "generadoEn"
        const val FIELD_ID = "id"
        const val FIELD_NICKNAME = "apodo"
        const val FIELD_GOALKEEPER = "arquero"
        const val MAX_EXPLANATION = 1500
    }
}
