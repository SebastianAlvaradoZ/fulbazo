package com.vapsa.fulbazo.domain.repository

import com.vapsa.fulbazo.domain.model.AuthResult
import com.vapsa.fulbazo.domain.model.NewUser
import com.vapsa.fulbazo.domain.model.ProfileUpdate
import com.vapsa.fulbazo.domain.model.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Contrato de autenticación. Los ViewModels dependen de esta interfaz y no
 * de una implementación concreta (falsa ahora, Firebase Auth más adelante).
 */
interface AuthRepository {

    /** Usuario con sesión iniciada, o `null` si no hay sesión. */
    val currentUser: StateFlow<User?>

    /**
     * Id de la cuenta con sesión guardada en el teléfono, o `null` si no hay. A
     * diferencia de [currentUser], no necesita cargar el perfil: sirve para el widget,
     * que se actualiza aunque la app no se haya abierto.
     */
    fun observeSessionUserId(): Flow<String?>

    /**
     * Recupera la sesión guardada al abrir la app y carga el perfil en [currentUser].
     * Devuelve `null` si no hay sesión o no se pudo cargar (se muestra el Login).
     */
    suspend fun restoreSession(): User?

    suspend fun login(email: String, password: String): AuthResult

    suspend fun register(newUser: NewUser): AuthResult

    /** Actualiza los datos del usuario con sesión. Falla si el apodo ya lo usa otro jugador. */
    suspend fun updateProfile(update: ProfileUpdate): AuthResult

    suspend fun requestPasswordReset(email: String): Result<Unit>

    /**
     * Elimina la cuenta con sesión después de confirmar la contraseña: borra sus datos
     * personales y sociales, cancela sus partidos futuros, deja su perfil público como
     * "Jugador eliminado" (para no romper el historial de los demás) y borra la cuenta.
     */
    suspend fun deleteAccount(password: String): AccountDeletionResult

    /** Cierra la sesión: [currentUser] pasa a `null`. */
    suspend fun logout()
}

enum class AccountDeletionResult { DELETED, INVALID_PASSWORD, NETWORK, FAILED }
