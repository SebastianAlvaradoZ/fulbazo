package com.vapsa.fulbazo.data.repository

import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.domain.repository.ChatReadRepository
import com.vapsa.fulbazo.domain.repository.ChatRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime
import java.util.UUID

/**
 * Chat en memoria para las pruebas. El partido de Umacollo ya tiene dos mensajes
 * de carlitos10 y mari.gol.
 */
class FakeChatRepository(
    private val latencyMillis: Long = 300,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
) : ChatRepository {

    private val messages = MutableStateFlow(
        listOf(
            ChatMessage("chat-1", FakeMatchRepository.SEED_MATCH_ID, "carlos", "¿Quién lleva pelota?", now().minusHours(3)),
            ChatMessage("chat-2", FakeMatchRepository.SEED_MATCH_ID, "maria", "Yo llevo la mía", now().minusHours(2)),
        ),
    )

    override fun observeMessages(matchId: String): Flow<List<ChatMessage>> =
        messages.map { list -> list.filter { it.matchId == matchId }.sortedBy { it.sentAt } }

    override suspend fun sendMessage(matchId: String, authorId: String, text: String): Result<Unit> {
        delay(latencyMillis)
        messages.update { it + ChatMessage(UUID.randomUUID().toString(), matchId, authorId, text, now()) }
        return Result.success(Unit)
    }

    override suspend fun deleteMessage(matchId: String, messageId: String): Result<Unit> {
        delay(latencyMillis)
        messages.update { list -> list.filterNot { it.id == messageId } }
        return Result.success(Unit)
    }
}

/** Marcas de lectura en memoria. */
class FakeChatReadRepository : ChatReadRepository {
    private val marks = MutableStateFlow(emptyMap<String, LocalDateTime>())

    override fun observeLastRead(matchId: String): Flow<LocalDateTime?> = marks.map { it[matchId] }

    override suspend fun markRead(matchId: String, upTo: LocalDateTime) {
        marks.update { current ->
            val previous = current[matchId]
            if (previous != null && !upTo.isAfter(previous)) current else current + (matchId to upTo)
        }
    }
}
