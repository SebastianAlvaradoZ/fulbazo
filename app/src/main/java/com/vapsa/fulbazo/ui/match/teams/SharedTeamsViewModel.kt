package com.vapsa.fulbazo.ui.match.teams

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.domain.model.SharedTeams
import com.vapsa.fulbazo.domain.model.TeamSide
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.MatchRepository
import com.vapsa.fulbazo.domain.repository.TeamsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class SharedTeamsUiState(
    val teams: SharedTeams? = null,
    val currentUserId: String? = null,
) {
    /** En qué equipo le tocó al usuario actual. */
    val mySide: TeamSide? get() = teams?.sideOf(currentUserId)
}

/**
 * Equipos que compartió el anfitrión, en tiempo real. Solo se leen si el usuario
 * juega en el partido (las reglas de Firestore no dejan a los demás).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = SharedTeamsViewModel.Factory::class)
class SharedTeamsViewModel @AssistedInject constructor(
    @Assisted private val matchId: String,
    authRepository: AuthRepository,
    matchRepository: MatchRepository,
    teamsRepository: TeamsRepository,
) : ViewModel() {

    private val viewer = combine(
        authRepository.currentUser.map { it?.id },
        matchRepository.observeMatches().map { matches -> matches.firstOrNull { it.id == matchId }?.playerIds.orEmpty() },
    ) { userId, playerIds -> userId to (userId != null && userId in playerIds) }
        .distinctUntilChanged()

    val uiState: StateFlow<SharedTeamsUiState> = viewer
        .flatMapLatest { (userId, isPlayer) ->
            if (!isPlayer) {
                flowOf(SharedTeamsUiState(currentUserId = userId))
            } else {
                teamsRepository.observeTeams(matchId).map { SharedTeamsUiState(it, userId) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SharedTeamsUiState())

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }

    /** Hilt crea el ViewModel con el [matchId] del partido. */
    @AssistedFactory
    interface Factory {
        fun create(matchId: String): SharedTeamsViewModel
    }
}
