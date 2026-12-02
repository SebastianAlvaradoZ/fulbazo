package com.vapsa.fulbazo.ui.profile

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeStatsRepository
import com.vapsa.fulbazo.domain.repository.AccountDeletionResult
import com.vapsa.fulbazo.domain.repository.AuthRepository
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun logout_clearsSessionAndSignalsNavigation() = runTest {
        val authRepository = FakeAuthRepository(latencyMillis = 0)
        authRepository.login("demo@fulbazo.com", "demo123")
        val viewModel = ProfileViewModel(authRepository, FakeStatsRepository(latencyMillis = 0))

        viewModel.logout()
        advanceUntilIdle()

        assertNull(authRepository.currentUser.value)
        assertTrue(viewModel.loggedOut.value)
    }

    @Test
    fun deletionErrorDoesNotSignOutAndAcceptedRequestClearsSession() = runTest {
        val fake = FakeAuthRepository(latencyMillis = 0)
        fake.login("demo@fulbazo.com", "demo123")
        val auth = object : AuthRepository by fake {
            override suspend fun requestAccountDeletion(password: String) =
                if (password == "confirmacion") AccountDeletionResult.REQUESTED
                else AccountDeletionResult.INVALID_PASSWORD
        }
        val viewModel = ProfileViewModel(auth, FakeStatsRepository(latencyMillis = 0))

        viewModel.requestDeletion("incorrecta")
        advanceUntilIdle()
        assertEquals(AccountDeletionResult.INVALID_PASSWORD, viewModel.deletionError.value)
        assertFalse(viewModel.deletionRequested.value)
        assertFalse(viewModel.loggedOut.value)
        assertNotNull(fake.currentUser.value)

        viewModel.requestDeletion("confirmacion")
        advanceUntilIdle()
        assertNull(viewModel.deletionError.value)
        assertTrue(viewModel.deletionRequested.value)
        assertNull(fake.currentUser.value)
        assertTrue(viewModel.loggedOut.value)
    }
}
