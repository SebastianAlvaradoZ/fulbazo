package com.vapsa.fulbazo.ui.invitations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.domain.model.InvitationStatus
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.InvitationRepository
import com.vapsa.fulbazo.domain.repository.MatchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Cantidad de invitaciones pendientes, para el contador de la campanita.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class InvitationBadgeViewModel @Inject constructor(
    authRepository: AuthRepository,
    invitationRepository: InvitationRepository,
    matchRepository: MatchRepository,
) : ViewModel() {

    val pendingCount: StateFlow<Int> = authRepository.currentUser
        .flatMapLatest { user ->
            if (user == null) {
                flowOf(0)
            } else {
                combine(invitationRepository.observeReceived(user.id), matchRepository.observeMatches()) { invitations, matches ->
                    val cancelled = matches.filter { it.status == MatchStatus.CANCELLED }.map { it.id }.toSet()
                    invitations.count { it.status == InvitationStatus.PENDING && it.matchId !in cancelled }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}
