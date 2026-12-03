package com.vapsa.fulbazo.data.local

import com.vapsa.fulbazo.domain.model.FieldSkill
import com.vapsa.fulbazo.domain.model.GoalkeeperSkill
import com.vapsa.fulbazo.domain.model.MatchRole
import com.vapsa.fulbazo.domain.model.SavedRatingDraft
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Convierte un borrador de evaluación a JSON y de vuelta. */
internal object RatingDraftCodec {

    @Serializable
    private data class Stored(
        val rol: String,
        val campo: Map<String, Int> = emptyMap(),
        val arquero: Map<String, Int> = emptyMap(),
        val comentario: String = "",
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(draft: SavedRatingDraft): String = json.encodeToString(
        Stored.serializer(),
        Stored(
            rol = draft.role.name,
            campo = draft.fieldSkills.mapKeys { it.key.name },
            arquero = draft.goalkeeperSkills.mapKeys { it.key.name },
            comentario = draft.comment,
        ),
    )

    /** `null` si el texto está dañado o es de una versión que ya no se entiende. */
    fun decode(text: String): SavedRatingDraft? = runCatching {
        val stored = json.decodeFromString(Stored.serializer(), text)
        SavedRatingDraft(
            role = MatchRole.valueOf(stored.rol),
            fieldSkills = stored.campo.mapNotNull { (k, v) -> FieldSkill.entries.firstOrNull { it.name == k }?.let { it to v } }.toMap(),
            goalkeeperSkills = stored.arquero.mapNotNull { (k, v) -> GoalkeeperSkill.entries.firstOrNull { it.name == k }?.let { it to v } }.toMap(),
            comment = stored.comentario,
        )
    }.getOrNull()
}
