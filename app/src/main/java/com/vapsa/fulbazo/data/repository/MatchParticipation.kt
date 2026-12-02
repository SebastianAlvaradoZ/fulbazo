package com.vapsa.fulbazo.data.repository

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.domain.repository.MatchClosedException
import com.vapsa.fulbazo.domain.repository.MatchFullException
import com.vapsa.fulbazo.domain.repository.NoConnectionException
import com.vapsa.fulbazo.domain.repository.ParticipationPermissionException
import java.time.LocalDateTime
import java.time.ZoneId

internal fun Match.withParticipant(userId: String, now: LocalDateTime): Match {
    if (userId in playerIds) return this
    if (status !in setOf(MatchStatus.OPEN, MatchStatus.FULL) || !dateTime.isAfter(now)) {
        throw MatchClosedException()
    }
    if (spotsLeft == 0) throw MatchFullException()
    val players = playerIds + userId
    return copy(playerIds = players, status = if (players.size == slots) MatchStatus.FULL else MatchStatus.OPEN)
}

internal fun Transaction.addParticipant(matchRef: DocumentReference, userId: String) {
    val match = get(matchRef).toMatch() ?: throw NoSuchElementException("El partido no existe")
    val joined = match.withParticipant(userId, LocalDateTime.now(ZoneId.of("America/Lima")))
    if (joined != match) update(matchRef, mapOf("jugadores" to joined.playerIds, "estado" to joined.status.name))
}

internal fun Result<Unit>.mapParticipationError(): Result<Unit> {
    val error = exceptionOrNull() as? FirebaseFirestoreException ?: return this
    // Firestore puede envolver una excepción de la transacción.
    generateSequence<Throwable>(error) { it.cause }
        .firstOrNull { it is MatchFullException || it is MatchClosedException }
        ?.let { return Result.failure(it) }
    return when (error.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> Result.failure(ParticipationPermissionException())
        FirebaseFirestoreException.Code.UNAVAILABLE -> Result.failure(NoConnectionException())
        else -> this
    }
}
