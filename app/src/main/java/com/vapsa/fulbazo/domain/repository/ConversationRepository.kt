package com.vapsa.fulbazo.domain.repository

import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.domain.model.Conversation
import kotlinx.coroutines.flow.Flow

/**
 * Mensajes de los grupos (`grupos/{id}/mensajes`) y de los chats privados entre amigos
 * (`chats/{a_b}/mensajes`). En cada [ChatMessage], `matchId` lleva la [Conversation.key].
 */
interface ConversationRepository {

    /** Últimos mensajes, del más antiguo al más nuevo; se actualiza en tiempo real. */
    fun observeMessages(conversation: Conversation): Flow<List<ChatMessage>>

    /** Envía un mensaje a nombre de [authorId]. El texto ya viene limpio. */
    suspend fun sendMessage(conversation: Conversation, authorId: String, text: String): Result<Unit>

    /** Borra un mensaje propio. */
    suspend fun deleteMessage(conversation: Conversation, messageId: String): Result<Unit>
}
