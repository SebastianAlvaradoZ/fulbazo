package com.vapsa.fulbazo.ui.match.rate

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.domain.model.FieldSkill
import com.vapsa.fulbazo.domain.model.GoalkeeperSkill
import com.vapsa.fulbazo.domain.model.MatchRole
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.domain.model.PlayerComment
import com.vapsa.fulbazo.domain.model.PlayerRating
import com.vapsa.fulbazo.domain.model.PlayerSummary
import com.vapsa.fulbazo.domain.model.SavedRatingDraft
import com.vapsa.fulbazo.domain.model.SkillScale
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.CommentRepository
import com.vapsa.fulbazo.domain.repository.CourtRepository
import com.vapsa.fulbazo.domain.repository.MatchRepository
import com.vapsa.fulbazo.domain.repository.PlayerRepository
import com.vapsa.fulbazo.domain.repository.RatingDraftRepository
import com.vapsa.fulbazo.domain.repository.RatingRepository
import com.vapsa.fulbazo.ui.match.MatchItem
import com.vapsa.fulbazo.ui.match.toItem
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

data class TeammateItem(
    val player: PlayerSummary,
    /** Rol con el que ya lo calificaste, o `null` si aún no. */
    val ratedAs: MatchRole?,
    /** Tiene una evaluación a medio hacer guardada en el teléfono. */
    val hasDraft: Boolean = false,
)

/** Calificación que se está editando en la hoja inferior. */
data class RatingDraft(
    val player: PlayerSummary,
    val role: MatchRole = MatchRole.FIELD,
    val fieldSkills: Map<FieldSkill, Int> = FieldSkill.entries.associateWith { SkillScale.DEFAULT },
    val goalkeeperSkills: Map<GoalkeeperSkill, Int> = GoalkeeperSkill.entries.associateWith { SkillScale.DEFAULT },
    /** Comentario opcional que verán en su perfil (y que lee el resumen de IA). */
    val comment: String = "",
)

data class RatePlayersUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val loadFailed: Boolean = false,
    /** El partido no terminó o el usuario no jugó en él. */
    val notAllowed: Boolean = false,
    val match: MatchItem? = null,
    val teammates: List<TeammateItem> = emptyList(),
    val draft: RatingDraft? = null,
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    /** Apodo del último jugador calificado, para mostrar la confirmación. */
    val savedNickname: String? = null,
) {
    val ratedCount: Int get() = teammates.count { it.ratedAs != null }
}

/**
 * Evaluar a los compañeros de un partido ya jugado.
 */
@HiltViewModel(assistedFactory = RatePlayersViewModel.Factory::class)
class RatePlayersViewModel(
    private val matchId: String,
    authRepository: AuthRepository,
    matchRepository: MatchRepository,
    courtRepository: CourtRepository,
    playerRepository: PlayerRepository,
    private val ratingRepository: RatingRepository,
    private val commentRepository: CommentRepository,
    private val draftRepository: RatingDraftRepository,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
) : ViewModel() {

    /** Constructor que usa Hilt; las pruebas usan el principal para fijar la hora y los tiempos. */
    @AssistedInject constructor(
        @Assisted matchId: String,
        authRepository: AuthRepository,
        matchRepository: MatchRepository,
        courtRepository: CourtRepository,
        playerRepository: PlayerRepository,
        ratingRepository: RatingRepository,
        commentRepository: CommentRepository,
        draftRepository: RatingDraftRepository,
        savedStateHandle: SavedStateHandle,
    ) : this(
        matchId = matchId,
        authRepository = authRepository,
        matchRepository = matchRepository,
        courtRepository = courtRepository,
        playerRepository = playerRepository,
        ratingRepository = ratingRepository,
        commentRepository = commentRepository,
        draftRepository = draftRepository,
        savedStateHandle = savedStateHandle,
        now = { LocalDateTime.now() },
    )

    private val userId: String? = authRepository.currentUser.value?.id

    private val draft = MutableStateFlow<RatingDraft?>(null)
    private val isSaving = MutableStateFlow(false)
    private val saveFailed = MutableStateFlow(false)
    private val savedNickname = MutableStateFlow<String?>(null)

    /** Últimas calificaciones dadas en este partido, para rellenar la hoja al editar. */
    private var myRatings: List<PlayerRating> = emptyList()

    /** Comentarios que ya dejé en este partido, para rellenar la hoja al editar. */
    private var myComments: List<PlayerComment> = emptyList()

    /** Evaluaciones a medio hacer guardadas en el teléfono; `null` mientras se leen. */
    private val savedDrafts = MutableStateFlow<Map<String, SavedRatingDraft>?>(null)

    init {
        if (userId != null) {
            viewModelScope.launch {
                commentRepository.observeCommentsBy(userId, matchId)
                    .catch { emit(emptyList()) }
                    .collect { myComments = it }
            }
            viewModelScope.launch {
                draftRepository.observeDrafts(matchId, userId)
                    .catch { emit(emptyMap()) }
                    .collect { savedDrafts.value = it }
            }
        } else {
            savedDrafts.value = emptyMap()
        }
        // Si el sistema cerró la app con la hoja abierta, se vuelve a abrir con lo que había.
        savedStateHandle.get<String>(OPEN_PLAYER_KEY)?.let { playerId ->
            viewModelScope.launch {
                savedDrafts.first { it != null }
                uiState.first { !it.isLoading }
                if (draft.value == null) openRating(playerId)
            }
        }
    }

    private val content = combine(
        matchRepository.observeMatches(),
        courtRepository.observeCourts(),
        playerRepository.observePlayers(),
        userId?.let { ratingRepository.observeRatingsBy(it, matchId) } ?: flowOf(emptyList()),
    ) { matches, courts, players, ratings ->
        myRatings = ratings
        val match = matches.firstOrNull { it.id == matchId }
            ?: return@combine RatePlayersUiState(isLoading = false, notFound = true)
        val finished = match.isFinishedAt(now())
        val played = userId != null && userId in match.playerIds
        if (!finished || !played) return@combine RatePlayersUiState(isLoading = false, notAllowed = true)

        val ratedRoles = ratings.associate { it.ratedId to it.role }
        RatePlayersUiState(
            isLoading = false,
            match = match.toItem(courts.associateBy { it.id }, players, userId),
            teammates = match.playerIds
                .filter { it != userId }
                .mapNotNull { id -> players[id]?.let { TeammateItem(it, ratedRoles[id]) } },
        )
    }.catch { emit(RatePlayersUiState(isLoading = false, loadFailed = true)) }
        .combine(savedDrafts) { state, drafts ->
            state.copy(teammates = state.teammates.map { it.copy(hasDraft = drafts?.containsKey(it.player.id) == true) })
        }

    val uiState: StateFlow<RatePlayersUiState> = combine(
        content,
        draft,
        isSaving,
        saveFailed,
        savedNickname,
    ) { state, currentDraft, saving, failed, saved ->
        state.copy(draft = currentDraft, isSaving = saving, saveFailed = failed, savedNickname = saved)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RatePlayersUiState(),
    )

    /**
     * Abre la hoja para calificar. La rellena con el borrador que quedó sin enviar o,
     * si no hay, con la evaluación que ya le diste.
     */
    fun openRating(playerId: String) {
        val teammate = uiState.value.teammates.firstOrNull { it.player.id == playerId } ?: return
        val previous = myRatings.firstOrNull { it.ratedId == playerId }
        val defaults = RatingDraft(
            player = teammate.player,
            comment = myComments.firstOrNull { it.playerId == playerId }?.text.orEmpty(),
        )
        val saved = savedDrafts.value?.get(playerId)
        savedStateHandle[OPEN_PLAYER_KEY] = playerId
        draft.value = if (saved != null) {
            defaults.copy(
                role = saved.role,
                fieldSkills = defaults.fieldSkills + saved.fieldSkills,
                goalkeeperSkills = defaults.goalkeeperSkills + saved.goalkeeperSkills,
                comment = saved.comment,
            )
        } else if (previous == null) {
            defaults
        } else {
            defaults.copy(
                role = previous.role,
                fieldSkills = defaults.fieldSkills + previous.fieldSkills,
                goalkeeperSkills = defaults.goalkeeperSkills + previous.goalkeeperSkills,
            )
        }
    }

    /** Cierra la hoja; lo que se cambió queda guardado como borrador. */
    fun dismissRating() {
        if (isSaving.value) return
        draft.value = null
        savedStateHandle.remove<String>(OPEN_PLAYER_KEY)
    }

    fun onRoleChange(role: MatchRole) {
        editDraft { it.copy(role = role) }
    }

    fun onFieldSkillChange(skill: FieldSkill, value: Int) {
        editDraft { it.copy(fieldSkills = it.fieldSkills + (skill to SkillScale.clamp(value))) }
    }

    fun onGoalkeeperSkillChange(skill: GoalkeeperSkill, value: Int) {
        editDraft { it.copy(goalkeeperSkills = it.goalkeeperSkills + (skill to SkillScale.clamp(value))) }
    }

    fun onCommentChange(text: String) {
        editDraft { it.copy(comment = text.take(PlayerComment.MAX_LENGTH)) }
    }

    /** Aplica el cambio y lo guarda en el teléfono, para no perderlo si se sale. */
    private fun editDraft(change: (RatingDraft) -> RatingDraft) {
        val updated = draft.value?.let(change) ?: return
        draft.value = updated
        val rater = userId ?: return
        viewModelScope.launch {
            draftRepository.saveDraft(
                matchId,
                rater,
                updated.player.id,
                SavedRatingDraft(updated.role, updated.fieldSkills, updated.goalkeeperSkills, updated.comment),
            )
        }
    }

    fun saveRating() {
        val current = draft.value ?: return
        val rater = userId ?: return
        if (isSaving.value) return

        // Solo se guardan las habilidades del rol elegido.
        val rating = PlayerRating(
            matchId = matchId,
            raterId = rater,
            ratedId = current.player.id,
            role = current.role,
            fieldSkills = if (current.role == MatchRole.FIELD) current.fieldSkills else emptyMap(),
            goalkeeperSkills = if (current.role == MatchRole.GOALKEEPER) current.goalkeeperSkills else emptyMap(),
        )
        isSaving.value = true
        saveFailed.value = false
        viewModelScope.launch {
            val previousComment = myComments.firstOrNull { it.playerId == current.player.id }?.text.orEmpty()
            val result = ratingRepository.submitRating(rating).mapCatching {
                // El comentario se guarda solo si cambió (vacío = se borra).
                if (current.comment.trim() != previousComment) {
                    commentRepository.saveComment(matchId, rater, current.player.id, current.comment).getOrThrow()
                }
            }
            isSaving.value = false
            if (result.isSuccess) {
                draft.value = null
                savedStateHandle.remove<String>(OPEN_PLAYER_KEY)
                draftRepository.deleteDraft(matchId, rater, current.player.id)
                savedNickname.value = current.player.nickname
            } else {
                saveFailed.value = true
            }
        }
    }

    fun onMessageShown() {
        savedNickname.value = null
        saveFailed.value = false
    }

    private companion object {
        /** Jugador cuya hoja estaba abierta (sobrevive a rotar y a que el sistema cierre la app). */
        const val OPEN_PLAYER_KEY = "evaluando"
    }

    /** Hilt crea el ViewModel con el [matchId] que recibe la pantalla. */
    @AssistedFactory
    interface Factory {
        fun create(matchId: String): RatePlayersViewModel
    }
}
