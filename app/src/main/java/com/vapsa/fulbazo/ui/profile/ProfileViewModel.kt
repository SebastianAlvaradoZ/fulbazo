package com.vapsa.fulbazo.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.domain.model.PlayerProfile
import com.vapsa.fulbazo.domain.model.User
import com.vapsa.fulbazo.domain.repository.AccountDeletionResult
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.StatsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Estado de la pantalla de perfil.
 */
data class ProfileUiState(
    val isLoading: Boolean = true,
    val user: User? = null,
    val stats: PlayerProfile? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    statsRepository: StatsRepository,
) : ViewModel() {

    private val _loggedOut = MutableStateFlow(false)

    /** `true` después de cerrar sesión: la vista vuelve al Login. */
    val loggedOut: StateFlow<Boolean> = _loggedOut.asStateFlow()

    private val _deletionAvailable = MutableStateFlow(false)
    val deletionAvailable = _deletionAvailable.asStateFlow()

    init {
        viewModelScope.launch { _deletionAvailable.value = authRepository.isAccountDeletionAvailable() }
    }

    private val _deleting = MutableStateFlow(false)
    val deleting = _deleting.asStateFlow()
    private val _deletionRequested = MutableStateFlow(false)
    val deletionRequested = _deletionRequested.asStateFlow()
    private val _deletionError = MutableStateFlow<AccountDeletionResult?>(null)
    val deletionError = _deletionError.asStateFlow()

    fun clearDeletionError() { _deletionError.value = null }

    fun requestDeletion(password: String) {
        if (password.isBlank() || !_deleting.compareAndSet(false, true)) return
        clearDeletionError()
        viewModelScope.launch {
            try {
                val result = authRepository.requestAccountDeletion(password)
                if (result == AccountDeletionResult.REQUESTED) {
                    _deletionRequested.value = true
                    closeSession()
                } else {
                    _deletionError.value = result
                }
            } finally {
                _deleting.value = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch { closeSession() }
    }

    private suspend fun closeSession() {
        authRepository.logout()
        _loggedOut.value = true
    }

    /** Se actualiza solo cuando cambian el usuario o sus estadísticas. */
    val uiState: StateFlow<ProfileUiState> = authRepository.currentUser
        .flatMapLatest { user ->
            if (user == null) {
                flowOf(ProfileUiState(isLoading = false))
            } else {
                statsRepository.observeProfile(user.id).map { stats ->
                    ProfileUiState(isLoading = false, user = user, stats = stats)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ProfileUiState(),
        )
}
