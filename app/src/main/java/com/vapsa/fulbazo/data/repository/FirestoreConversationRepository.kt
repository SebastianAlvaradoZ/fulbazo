package com.vapsa.fulbazo.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.vapsa.fulbazo.data.remote.Collections
import com.vapsa.fulbazo.data.remote.FirestoreWriter
import com.vapsa.fulbazo.data.remote.snapshotFlow
import com.vapsa.fulbazo.data.remote.toLocalDateTime
import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.domain.model.Conversation
import com.vapsa.fulbazo.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mensajes en `grupos/{id}/mensajes` y `chats/{a_b}/mensajes`. Las reglas de Firestore
 * dejan leer y escribir solo a los del grupo o a los dos amigos del chat.
 */
@Singleton
class FirestoreConversationRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val writer: FirestoreWriter,
) : ConversationRepository {

    private fun messages(conversation: Conversation) = when (conversation) {
        is Conversation.Group -> firestore.collection(Collections.GROUPS).document(conversation.groupId)
        is Conversation.Direct -> firestore.collection(Collections.CHATS).document(conversation.chatId)
    }.collection(Collections.MESSAGES)

    override fun observeMessages(conversation: Conversation): Flow<List<ChatMessage>> =
        messages(conversation)
            .orderBy(FIELD_SENT_AT, Query.Direction.ASCENDING)
            .limitToLast(MAX_LOADED)
            .snapshotFlow()
            .map { snapshot -> snapshot.documents.mapNotNull { it.toChatMessage(conversation.key) } }

    override suspend fun sendMessage(conversation: Conversation, authorId: String, text: String): Result<Unit> =
        writer.write(TAG) {
            messages(conversation).add(
                mapOf(
                    FIELD_AUTHOR to authorId,
                    FIELD_TEXT to text,
                    FIELD_SENT_AT to FieldValue.serverTimestamp(),
                ),
            ).await()
            Unit
        }

    override suspend fun deleteMessage(conversation: Conversation, messageId: String): Result<Unit> =
        writer.write(TAG) {
            messages(conversation).document(messageId).delete().await()
            Unit
        }

    private fun DocumentSnapshot.toChatMessage(key: String): ChatMessage? {
        // Mientras el servidor no confirma la hora, se usa una estimada (el mensaje se ve al instante).
        val sentAt = getTimestamp(FIELD_SENT_AT, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
        return ChatMessage(
            id = id,
            matchId = key,
            authorId = getString(FIELD_AUTHOR) ?: return null,
            text = getString(FIELD_TEXT) ?: return null,
            sentAt = sentAt.toLocalDateTime(),
        )
    }

    private companion object {
        const val TAG = "FirestoreConversations"
        const val FIELD_AUTHOR = "autorId"
        const val FIELD_TEXT = "texto"
        const val FIELD_SENT_AT = "enviadoEn"

        /** Se cargan los últimos; así la lista nunca crece sin límite. */
        const val MAX_LOADED = 200L
    }
}
