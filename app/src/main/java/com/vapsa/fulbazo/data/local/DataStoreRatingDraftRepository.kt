package com.vapsa.fulbazo.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vapsa.fulbazo.domain.model.SavedRatingDraft
import com.vapsa.fulbazo.domain.repository.RatingDraftRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.ratingDraftStore: DataStore<Preferences> by preferencesDataStore(name = "borradores_evaluacion")

/**
 * Guarda en el teléfono las evaluaciones a medio hacer: sobreviven a salir de la
 * pantalla, cerrar la app o que el sistema la mate. Cada borrador es un JSON en la
 * clave `borrador_{partido}_{evaluador}_{jugador}`.
 */
@Singleton
class DataStoreRatingDraftRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : RatingDraftRepository {

    private fun prefix(matchId: String, raterId: String) = "borrador_${matchId}_${raterId}_"

    override fun observeDrafts(matchId: String, raterId: String): Flow<Map<String, SavedRatingDraft>> {
        val prefix = prefix(matchId, raterId)
        return context.ratingDraftStore.data.map { prefs ->
            prefs.asMap().mapNotNull { (key, value) ->
                val playerId = key.name.takeIf { it.startsWith(prefix) }?.removePrefix(prefix) ?: return@mapNotNull null
                RatingDraftCodec.decode(value as? String ?: return@mapNotNull null)?.let { playerId to it }
            }.toMap()
        }
    }

    override suspend fun saveDraft(matchId: String, raterId: String, playerId: String, draft: SavedRatingDraft) {
        context.ratingDraftStore.edit { it[stringPreferencesKey(prefix(matchId, raterId) + playerId)] = RatingDraftCodec.encode(draft) }
    }

    override suspend fun deleteDraft(matchId: String, raterId: String, playerId: String) {
        context.ratingDraftStore.edit { it.remove(stringPreferencesKey(prefix(matchId, raterId) + playerId)) }
    }
}
