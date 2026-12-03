package com.vapsa.fulbazo.domain.model

/**
 * Evaluación a medio hacer de un compañero, guardada en el teléfono para no perderla
 * si se sale de la pantalla antes de enviarla.
 */
data class SavedRatingDraft(
    val role: MatchRole,
    val fieldSkills: Map<FieldSkill, Int>,
    val goalkeeperSkills: Map<GoalkeeperSkill, Int>,
    val comment: String,
)
