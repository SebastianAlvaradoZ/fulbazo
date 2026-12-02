package com.vapsa.fulbazo.domain.model

import java.time.LocalDateTime

/** Mensaje del chat de un partido. Solo lo ven el anfitrión y los jugadores inscritos. */
data class ChatMessage(
    val id: String,
    val matchId: String,
    val authorId: String,
    val text: String,
    val sentAt: LocalDateTime,
) {
    companion object {
        const val MAX_LENGTH = 300
    }
}
