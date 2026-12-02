package com.vapsa.fulbazo.ui.auth.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.domain.model.AuthResult
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.validation.FieldError
import com.vapsa.fulbazo.domain.validation.UserValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, emailError = null, authError = null, resetStatus = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, passwordError = null, authError = null) }
    }

    fun login() {
        val state = _uiState.value
        if (state.isLoading) return

        val emailError = UserValidator.validateEmail(state.email)
        val passwordError = if (state.password.isEmpty()) FieldError.REQUIRED else null
        if (emailError != null || passwordError != null) {
            _uiState.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }

        _uiState.update { it.copy(isLoading = true, authError = null, resetStatus = null) }
        viewModelScope.launch {
            when (val result = authRepository.login(state.email.trim(), state.password)) {
                is AuthResult.Success -> _uiState.update {
                    it.copy(isLoading = false, isLoggedIn = true)
                }
                is AuthResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, authError = result.error)
                }
            }
        }
    }

    fun requestPasswordReset() {
        val state = _uiState.value
        if (state.isLoading) return
        val email = state.email.trim()
        val error = UserValidator.validateEmail(email)
        if (error != null) {
            _uiState.update { it.copy(emailError = error, resetStatus = null) }
            return
        }

        _uiState.update { it.copy(isLoading = true, authError = null, resetStatus = null) }
        viewModelScope.launch {
            val sent = authRepository.requestPasswordReset(email).isSuccess
            _uiState.update {
                it.copy(isLoading = false, resetStatus = if (sent) PasswordResetStatus.SENT else PasswordResetStatus.FAILED)
            }
        }
    }

    /** La vista llama a esto después de navegar, para no repetir la navegación. */
    fun onLoginHandled() {
        _uiState.update { it.copy(isLoggedIn = false) }
    }
}
