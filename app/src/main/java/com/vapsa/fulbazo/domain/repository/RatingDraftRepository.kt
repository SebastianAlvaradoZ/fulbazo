package com.vapsa.fulbazo.domain.repository

import com.vapsa.fulbazo.domain.model.SavedRatingDraft
import kotlinx.coroutines.flow.Flow

/** Borradores de evaluación, por partido, evaluador y jugador evaluado. */
interface RatingDraftRepository {

    /** Borradores de [raterId] en [matchId], por id del jugador evaluado. */
    fun observeDrafts(matchId: String, raterId: String): Flow<Map<String, SavedRatingDraft>>

    suspend fun saveDraft(matchId: String, raterId: String, playerId: String, draft: SavedRatingDraft)

    suspend fun deleteDraft(matchId: String, raterId: String, playerId: String)
}
