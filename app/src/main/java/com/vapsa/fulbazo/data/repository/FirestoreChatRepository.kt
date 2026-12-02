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
import com.vapsa.fulbazo.domain.repository.ChatRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mensajes en `partidos/{partidoId}/mensajes/{id}`. Las reglas de Firestore dejan
 * leer y escribir solo a los jugadores del partido, y escribir mientras no termine.
 */
@Singleton
class FirestoreChatRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val writer: FirestoreWriter,
) : ChatRepository {

    private fun messages(matchId: String) =
        firestore.collection(Collections.MATCHES).document(matchId).collection(Collections.MESSAGES)

    override fun observeMessages(matchId: String): Flow<List<ChatMessage>> =
        messages(matchId)
            .orderBy(FIELD_SENT_AT, Query.Direction.ASCENDING)
            .limitToLast(MAX_LOADED)
            .snapshotFlow()
            .map { snapshot -> snapshot.documents.mapNotNull { it.toChatMessage(matchId) } }

    override suspend fun sendMessage(matchId: String, authorId: String, text: String): Result<Unit> = writer.write(TAG) {
        messages(matchId).add(
            mapOf(
                FIELD_AUTHOR to authorId,
                FIELD_TEXT to text,
                FIELD_SENT_AT to FieldValue.serverTimestamp(),
            ),
        ).await()
        Unit
    }

    override suspend fun deleteMessage(matchId: String, messageId: String): Result<Unit> = writer.write(TAG) {
        messages(matchId).document(messageId).delete().await()
        Unit
    }

    private fun DocumentSnapshot.toChatMessage(matchId: String): ChatMessage? {
        // Mientras el servidor no confirma la hora, se usa una estimada (el mensaje se ve al instante).
        val sentAt = getTimestamp(FIELD_SENT_AT, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
        return ChatMessage(
            id = id,
            matchId = matchId,
            authorId = getString(FIELD_AUTHOR) ?: return null,
            text = getString(FIELD_TEXT) ?: return null,
            sentAt = sentAt.toLocalDateTime(),
        )
    }

    private companion object {
        const val TAG = "FirestoreChat"
        const val FIELD_AUTHOR = "autorId"
        const val FIELD_TEXT = "texto"
        const val FIELD_SENT_AT = "enviadoEn"

        /** Un partido no debería tener más; así la lista nunca crece sin límite. */
        const val MAX_LOADED = 300L
    }
}
