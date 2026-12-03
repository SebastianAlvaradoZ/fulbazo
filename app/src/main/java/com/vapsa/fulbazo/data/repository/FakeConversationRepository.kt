package com.vapsa.fulbazo.data.repository

import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.domain.model.Conversation
import com.vapsa.fulbazo.domain.repository.ConversationRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime
import java.util.UUID

/**
 * Chats de grupos y privados en memoria. El grupo "Pichanga de los jueves" tiene un
 * mensaje de carlitos10, y carlitos10 le escribió a demo por privado.
 */
class FakeConversationRepository(
    private val latencyMillis: Long = 300,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
) : ConversationRepository {

    private val messages = MutableStateFlow(
        listOf(
            ChatMessage("grupo-1", Conversation.Group(SEED_GROUP_ID).key, "carlos", "¿Jugamos el jueves a las 8?", now().minusHours(5)),
            ChatMessage("privado-1", Conversation.direct("carlos", "demo").key, "carlos", "Oye, ¿vienes mañana?", now().minusHours(1)),
        ),
    )

    override fun observeMessages(conversation: Conversation): Flow<List<ChatMessage>> =
        messages.map { list -> list.filter { it.matchId == conversation.key }.sortedBy { it.sentAt } }

    override suspend fun sendMessage(conversation: Conversation, authorId: String, text: String): Result<Unit> {
        delay(latencyMillis)
        messages.update { it + ChatMessage(UUID.randomUUID().toString(), conversation.key, authorId, text, now()) }
        return Result.success(Unit)
    }

    override suspend fun deleteMessage(conversation: Conversation, messageId: String): Result<Unit> {
        delay(latencyMillis)
        messages.update { list -> list.filterNot { it.id == messageId } }
        return Result.success(Unit)
    }

    companion object {
        /** Grupo de demo (ver [FakeGroupRepository]). */
        const val SEED_GROUP_ID = "group-pichanga"
    }
}
