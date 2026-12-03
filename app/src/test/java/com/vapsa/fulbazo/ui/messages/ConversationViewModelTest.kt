package com.vapsa.fulbazo.ui.messages

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeChatReadRepository
import com.vapsa.fulbazo.data.repository.FakeConversationRepository
import com.vapsa.fulbazo.data.repository.FakeFriendRepository
import com.vapsa.fulbazo.data.repository.FakeGroupRepository
import com.vapsa.fulbazo.data.repository.FakePlayerRepository
import com.vapsa.fulbazo.domain.model.Conversation
import com.vapsa.fulbazo.ui.match.chat.ChatEntry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val auth = FakeAuthRepository(latencyMillis = 0)
    private val groups = FakeGroupRepository(latencyMillis = 0)
    private val friends = FakeFriendRepository(latencyMillis = 0)
    private val conversations = FakeConversationRepository(latencyMillis = 0)
    private val reads = FakeChatReadRepository()

    private fun kotlinx.coroutines.test.TestScope.open(key: String): ConversationViewModel {
        val viewModel = ConversationViewModel(key, auth, groups, friends, FakePlayerRepository(auth), conversations, reads)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        return viewModel
    }

    @Test
    fun groupChat_showsNameMembersAndMessages_andMarksThemRead() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        val viewModel = open(Conversation.Group("group-pichanga").key)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isConversation)
        assertEquals("Pichanga de los jueves", state.title)
        assertEquals("carlitos10, mari.gol", state.subtitle)
        assertTrue(state.canWrite)
        val message = state.entries.filterIsInstance<ChatEntry.Message>().single()
        assertEquals("¿Jugamos el jueves a las 8?", message.text)
        assertNotNull(reads.observeLastRead("grupo_group-pichanga").first())
    }

    @Test
    fun privateChat_sendsAndDeletesMyMessage() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        val viewModel = open(Conversation.direct("demo", "maria").key)
        advanceUntilIdle()
        assertEquals("mari.gol", viewModel.uiState.value.title)
        assertTrue(viewModel.uiState.value.isEmpty)

        viewModel.onDraftChange("  ¿Juegas el sábado?  ")
        viewModel.send()
        advanceUntilIdle()
        val sent = viewModel.uiState.value.entries.filterIsInstance<ChatEntry.Message>().single()
        assertEquals("¿Juegas el sábado?", sent.text)
        assertTrue(sent.isMine)
        assertEquals("", viewModel.uiState.value.draft)

        viewModel.delete(sent.id)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isEmpty)
    }

    @Test
    fun othersMessages_cannotBeDeleted() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        val viewModel = open(Conversation.direct("demo", "carlos").key)
        advanceUntilIdle()
        viewModel.delete("privado-1")
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.entries.filterIsInstance<ChatEntry.Message>().size)
    }

    @Test
    fun notAFriend_orNotInTheGroup_cannotEnter() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        groups.createGroup("carlos", "Sin demo", listOf("maria"))
        val strangerGroup = groups.observeGroupsWithMember("carlos").first().first { it.name == "Sin demo" }

        listOf(
            Conversation.direct("demo", "jose").key,
            Conversation.direct("carlos", "maria").key,
            Conversation.Group(strangerGroup.id).key,
            "cualquier-cosa",
        ).forEach { key ->
            val state = open(key).also { advanceUntilIdle() }.uiState.value
            assertTrue(key, state.notMember)
            assertFalse(key, state.canWrite)
        }
    }

    @Test
    fun removingTheFriend_closesThePrivateChat() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        val viewModel = open(Conversation.direct("demo", "carlos").key)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.notMember)

        friends.removeFriend("demo", "carlos")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.notMember)
    }
}
