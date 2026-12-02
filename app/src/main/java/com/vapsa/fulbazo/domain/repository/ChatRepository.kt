package com.vapsa.fulbazo.domain.repository

import com.vapsa.fulbazo.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/** Chat de cada partido: `partidos/{id}/mensajes`. */
interface ChatRepository {

    /** Mensajes del partido, del más antiguo al más nuevo; se actualiza en tiempo real. */
    fun observeMessages(matchId: String): Flow<List<ChatMessage>>

    /** Envía un mensaje a nombre de [authorId]. El texto ya viene limpio. */
    suspend fun sendMessage(matchId: String, authorId: String, text: String): Result<Unit>

    /** Borra un mensaje propio. */
    suspend fun deleteMessage(matchId: String, messageId: String): Result<Unit>
}

/** Hasta dónde leyó el usuario cada chat, para contar los mensajes nuevos. Se guarda en el teléfono. */
interface ChatReadRepository {

    fun observeLastRead(matchId: String): Flow<LocalDateTime?>

    suspend fun markRead(matchId: String, upTo: LocalDateTime)
}
