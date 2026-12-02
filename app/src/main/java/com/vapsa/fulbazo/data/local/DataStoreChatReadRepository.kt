package com.vapsa.fulbazo.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vapsa.fulbazo.domain.repository.ChatReadRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

private val Context.chatReadStore: DataStore<Preferences> by preferencesDataStore(name = "chat_leidos")

/** Guarda en el teléfono la hora del último mensaje leído de cada chat. */
@Singleton
class DataStoreChatReadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : ChatReadRepository {

    private fun key(matchId: String) = stringPreferencesKey("leido_$matchId")

    override fun observeLastRead(matchId: String): Flow<LocalDateTime?> =
        context.chatReadStore.data.map { prefs -> prefs[key(matchId)]?.let(LocalDateTime::parse) }

    override suspend fun markRead(matchId: String, upTo: LocalDateTime) {
        context.chatReadStore.edit { prefs ->
            val previous = prefs[key(matchId)]?.let(LocalDateTime::parse)
            if (previous == null || upTo.isAfter(previous)) prefs[key(matchId)] = upTo.toString()
        }
    }
}
