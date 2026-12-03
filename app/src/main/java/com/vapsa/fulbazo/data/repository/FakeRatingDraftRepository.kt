package com.vapsa.fulbazo.data.repository

import com.vapsa.fulbazo.domain.model.SavedRatingDraft
import com.vapsa.fulbazo.domain.repository.RatingDraftRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Borradores de evaluación en memoria, para las pruebas. */
class FakeRatingDraftRepository : RatingDraftRepository {

    private val drafts = MutableStateFlow<Map<Triple<String, String, String>, SavedRatingDraft>>(emptyMap())

    override fun observeDrafts(matchId: String, raterId: String): Flow<Map<String, SavedRatingDraft>> =
        drafts.map { all ->
            all.filterKeys { it.first == matchId && it.second == raterId }.mapKeys { it.key.third }
        }

    override suspend fun saveDraft(matchId: String, raterId: String, playerId: String, draft: SavedRatingDraft) {
        drafts.update { it + (Triple(matchId, raterId, playerId) to draft) }
    }

    override suspend fun deleteDraft(matchId: String, raterId: String, playerId: String) {
        drafts.update { it - Triple(matchId, raterId, playerId) }
    }
}
