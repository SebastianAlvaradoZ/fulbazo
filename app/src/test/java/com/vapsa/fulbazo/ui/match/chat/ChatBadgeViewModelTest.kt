package com.vapsa.fulbazo.ui.match.chat

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeChatReadRepository
import com.vapsa.fulbazo.data.repository.FakeChatRepository
import com.vapsa.fulbazo.data.repository.FakeMatchRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class ChatBadgeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val matchId = FakeMatchRepository.SEED_MATCH_ID
    private val auth = FakeAuthRepository(latencyMillis = 0)
    private val chat = FakeChatRepository(latencyMillis = 0)
    private val reads = FakeChatReadRepository()

    @Test
    fun countsOthersMessagesAfterTheLastRead() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        val viewModel = ChatBadgeViewModel(matchId, auth, chat, reads)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.unreadCount.collect() }
        advanceUntilIdle()
        assertEquals(2, viewModel.unreadCount.value)

        // Mis propios mensajes no cuentan.
        chat.sendMessage(matchId, "demo", "Voy")
        advanceUntilIdle()
        assertEquals(2, viewModel.unreadCount.value)

        reads.markRead(matchId, LocalDateTime.now().plusMinutes(1))
        advanceUntilIdle()
        assertEquals(0, viewModel.unreadCount.value)
    }
}
