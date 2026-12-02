package com.vapsa.fulbazo.ui.match.chat

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeChatReadRepository
import com.vapsa.fulbazo.data.repository.FakeChatRepository
import com.vapsa.fulbazo.data.repository.FakeCourtRepository
import com.vapsa.fulbazo.data.repository.FakeMatchRepository
import com.vapsa.fulbazo.data.repository.FakePlayerRepository
import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.domain.model.PlayerSummary
import com.vapsa.fulbazo.domain.repository.ChatRepository
import com.vapsa.fulbazo.domain.repository.NoConnectionException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class MatchChatViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val matchId = FakeMatchRepository.SEED_MATCH_ID
    private val auth = FakeAuthRepository(latencyMillis = 0)
    private val matches = FakeMatchRepository(latencyMillis = 0)
    private val chat = FakeChatRepository(latencyMillis = 0)
    private val reads = FakeChatReadRepository()

    private suspend fun TestScope.viewModel(
        joined: Boolean = true,
        chatRepository: ChatRepository = chat,
    ): MatchChatViewModel {
        auth.login("demo@fulbazo.com", "demo123")
        if (joined) matches.joinMatch(matchId, "demo")
        val viewModel = MatchChatViewModel(
            matchId, auth, matches, FakeCourtRepository(), FakePlayerRepository(auth), chatRepository, reads,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()
        return viewModel
    }

    private fun MatchChatUiState.messages() = entries.filterIsInstance<ChatEntry.Message>()

    @Test
    fun notAPlayer_cannotSeeTheChat() = runTest {
        val state = viewModel(joined = false).uiState.value

        assertTrue(state.notMember)
        assertTrue(state.entries.isEmpty())
        assertFalse(state.canWrite)
    }

    @Test
    fun player_seesMessagesWithAuthorsAndADayHeader() = runTest {
        val state = viewModel().uiState.value

        assertFalse(state.notMember)
        assertEquals("Losa Deportiva Umacollo", state.courtName)
        assertTrue(state.entries.first() is ChatEntry.DayHeader)
        assertEquals(listOf("carlitos10", "mari.gol"), state.messages().map { it.author?.nickname })
        assertTrue(state.messages().none { it.isMine })
        assertTrue(state.canWrite)
    }

    @Test
    fun sending_addsMyMessageAndClearsTheDraft() = runTest {
        val viewModel = viewModel()

        viewModel.onDraftChange("  Llego a las 7  ")
        viewModel.send()
        advanceUntilIdle()

        val mine = viewModel.uiState.value.messages().last()
        assertEquals("Llego a las 7", mine.text)
        assertTrue(mine.isMine)
        assertEquals("", viewModel.uiState.value.draft)
    }

    @Test
    fun blankDraft_isNotSent() = runTest {
        val viewModel = viewModel()

        viewModel.onDraftChange("   ")
        viewModel.send()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.messages().size)
        assertFalse(viewModel.uiState.value.canSend)
    }

    @Test
    fun draft_isCutAtTheMaximum() = runTest {
        val viewModel = viewModel()

        viewModel.onDraftChange("a".repeat(ChatMessage.MAX_LENGTH + 50))
        advanceUntilIdle()

        assertEquals(ChatMessage.MAX_LENGTH, viewModel.uiState.value.draft.length)
    }

    @Test
    fun cancelledMatch_isReadOnly() = runTest {
        val viewModel = viewModel()

        matches.cancelMatch(matchId, "carlos")
        advanceUntilIdle()
        viewModel.onDraftChange("¿Se juega?")
        viewModel.send()
        advanceUntilIdle()

        assertEquals(ChatClosedReason.CANCELLED, viewModel.uiState.value.closedReason)
        assertEquals(2, viewModel.uiState.value.messages().size)
    }

    @Test
    fun withoutConnection_showsTheErrorAndKeepsTheDraft() = runTest {
        val offline = object : ChatRepository by chat {
            override suspend fun sendMessage(matchId: String, authorId: String, text: String) =
                Result.failure<Unit>(NoConnectionException())
        }
        val viewModel = viewModel(chatRepository = offline)

        viewModel.onDraftChange("Hola")
        viewModel.send()
        advanceUntilIdle()

        assertEquals(ChatError.NETWORK, viewModel.uiState.value.error)
        assertEquals("Hola", viewModel.uiState.value.draft)
        viewModel.onErrorShown()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun onlyMyOwnMessagesCanBeDeleted() = runTest {
        val viewModel = viewModel()
        viewModel.onDraftChange("Mensaje equivocado")
        viewModel.send()
        advanceUntilIdle()
        val mine = viewModel.uiState.value.messages().last()

        viewModel.delete("chat-1") // de carlitos10: no se borra
        viewModel.delete(mine.id)
        advanceUntilIdle()

        assertEquals(listOf("chat-1", "chat-2"), viewModel.uiState.value.messages().map { it.id })
    }

    @Test
    fun seeingTheChat_marksItAsRead() = runTest {
        viewModel()

        assertNotNull(reads.observeLastRead(matchId).first())
    }

    @Test
    fun consecutiveMessagesOfTheSameAuthor_showTheAuthorOnce() {
        val time = LocalDateTime.of(2026, 12, 2, 18, 0)
        val players = mapOf("carlos" to PlayerSummary("carlos", "carlitos10", "Carlos", "Yanahuara"))
        val entries = buildEntries(
            listOf(
                ChatMessage("1", "m", "carlos", "Hola", time),
                ChatMessage("2", "m", "carlos", "¿Quién va?", time.plusMinutes(1)),
                ChatMessage("3", "m", "demo", "Yo", time.plusMinutes(2)),
                ChatMessage("4", "m", "carlos", "Mañana igual", time.plusDays(1)),
            ),
            players,
            myId = "demo",
        )

        assertEquals(2, entries.count { it is ChatEntry.DayHeader })
        val messages = entries.filterIsInstance<ChatEntry.Message>()
        assertEquals(listOf(true, false, true, true), messages.map { it.showAuthor })
        assertEquals(listOf(false, false, true, false), messages.map { it.isMine })
    }
}
