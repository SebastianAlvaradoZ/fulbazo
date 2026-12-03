package com.vapsa.fulbazo.ui.match.chat

import com.vapsa.fulbazo.domain.model.PlayerSummary
import java.time.LocalDate
import java.time.LocalDateTime

/** Por qué no se puede escribir. */
enum class ChatClosedReason { CANCELLED, FINISHED }

enum class ChatError { NETWORK, FAILED }

/** Una fila de la lista: separador de día o mensaje. */
sealed interface ChatEntry {
    val key: String

    data class DayHeader(val date: LocalDate) : ChatEntry {
        override val key: String get() = "dia-$date"
    }

    data class Message(
        val id: String,
        val text: String,
        val sentAt: LocalDateTime,
        val author: PlayerSummary?,
        val isMine: Boolean,
        /** El primero de varios seguidos del mismo autor muestra su avatar y apodo. */
        val showAuthor: Boolean,
    ) : ChatEntry {
        override val key: String get() = id
    }
}

data class MatchChatUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    /** Quien no juega el partido no puede ver el chat. */
    val notMember: Boolean = false,
    /** Chat de un grupo o privado (no de un partido): usa [title] y [subtitle]. */
    val isConversation: Boolean = false,
    val title: String = "",
    val subtitle: String = "",
    val courtName: String = "",
    val matchDateTime: LocalDateTime? = null,
    val entries: List<ChatEntry> = emptyList(),
    val closedReason: ChatClosedReason? = null,
    val draft: String = "",
    val isSending: Boolean = false,
    val error: ChatError? = null,
) {
    val canWrite: Boolean get() = !notMember && closedReason == null
    val canSend: Boolean get() = canWrite && !isSending && draft.isNotBlank()
    val isEmpty: Boolean get() = entries.isEmpty()
}
