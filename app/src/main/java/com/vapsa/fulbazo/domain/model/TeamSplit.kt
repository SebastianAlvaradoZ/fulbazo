package com.vapsa.fulbazo.domain.model

import java.time.LocalDateTime

/**
 * Lo que se sabe de un jugador para armar equipos: su autoevaluación y lo que
 * opina la comunidad, ya resumidos en números del 1 al 5.
 */
data class TeamPlayer(
    val id: String,
    val nickname: String,
    val mainPosition: Position? = null,
    val isGoalkeeper: Boolean = false,
    /** Nivel de campo según él mismo ("Cómo me veo"), o `null` si no lo llenó. */
    val selfFieldLevel: Double? = null,
    /** Nivel de campo según la comunidad ("Cómo me ven"), o `null` si nadie lo calificó. */
    val communityFieldLevel: Double? = null,
    val communityVotes: Int = 0,
    /** Nivel como arquero (comunidad o, si no hay, el propio), o `null` si no ataja. */
    val goalkeeperLevel: Double? = null,
) {
    /** Nivel para comparar: lo que dice la comunidad pesa más que la autoevaluación. */
    val estimatedLevel: Double get() = communityFieldLevel ?: selfFieldLevel ?: SkillScale.DEFAULT.toDouble()
}

/** Dos equipos con los ids de sus jugadores y por qué quedan parejos. */
data class TeamSplit(
    val teamA: List<String>,
    val teamB: List<String>,
    val explanation: String,
    /** `false` cuando la IA falló y se usó el reparto automático de respaldo. */
    val generatedByAi: Boolean,
)

/** Un jugador ya ubicado en un equipo, listo para mostrarse. */
data class TeamMember(val id: String, val nickname: String, val isGoalkeeper: Boolean)

/** Equipo A o B. */
enum class TeamSide { A, B }

/**
 * Equipos que el anfitrión compartió con los jugadores del partido. Se guardan en
 * `partidos/{id}/equipos/actual` y todos los ven en tiempo real.
 */
data class SharedTeams(
    val teamA: List<TeamMember>,
    val teamB: List<TeamMember>,
    val explanation: String,
    /** `false` si fue el reparto automático de respaldo (sin IA). */
    val generatedByAi: Boolean,
    val generatedAt: LocalDateTime? = null,
) {
    /** En qué equipo quedó [playerId], o `null` si no está en ninguno. */
    fun sideOf(playerId: String?): TeamSide? = when {
        playerId == null -> null
        teamA.any { it.id == playerId } -> TeamSide.A
        teamB.any { it.id == playerId } -> TeamSide.B
        else -> null
    }
}
