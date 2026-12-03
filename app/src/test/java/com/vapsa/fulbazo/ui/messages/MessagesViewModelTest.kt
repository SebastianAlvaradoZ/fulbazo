package com.vapsa.fulbazo.ui.messages

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeChatReadRepository
import com.vapsa.fulbazo.data.repository.FakeConversationRepository
import com.vapsa.fulbazo.data.repository.FakeFriendRepository
import com.vapsa.fulbazo.data.repository.FakeGroupRepository
import com.vapsa.fulbazo.data.repository.FakePlayerRepository
import com.vapsa.fulbazo.domain.model.Conversation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val auth = FakeAuthRepository(latencyMillis = 0)
    private val groups = FakeGroupRepository(latencyMillis = 0)
    private val friends = FakeFriendRepository(latencyMillis = 0)
    private val conversations = FakeConversationRepository(latencyMillis = 0)
    private val reads = FakeChatReadRepository()
    private val inbox = InboxSource(auth, groups, friends, FakePlayerRepository(auth), conversations, reads)

    private val privateWithCarlos = Conversation.direct("demo", "carlos")
    private val pichanga = Conversation.Group("group-pichanga")

    @Test
    fun inbox_listsGroupsAndFriends_newestFirst() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        val viewModel = MessagesViewModel(inbox)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()

        val items = viewModel.uiState.value.items
        // Con mensajes (del más nuevo al más antiguo), luego el grupo sin mensajes y la amiga.
        assertEquals(
            listOf("carlitos10", "Pichanga de los jueves", "Fulbito del sábado", "mari.gol"),
            items.map { it.title },
        )
        assertEquals("Oye, ¿vienes mañana?", items[0].lastMessage)
        assertEquals("carlitos10", items[1].lastAuthor)
        assertTrue(items.all { it.unreadCount == if (it.lastMessage != null) 1 else 0 })
    }

    @Test
    fun badge_sumsUnread_andMyMessagesDoNotCount() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        val badge = MessagesBadgeViewModel(inbox)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { badge.unreadCount.collect() }
        advanceUntilIdle()
        assertEquals(2, badge.unreadCount.value)

        conversations.sendMessage(pichanga, "demo", "Yo llevo pelota")
        advanceUntilIdle()
        assertEquals(2, badge.unreadCount.value)

        reads.markRead(privateWithCarlos.key, LocalDateTime.now().plusMinutes(1))
        advanceUntilIdle()
        assertEquals(1, badge.unreadCount.value)
    }

    @Test
    fun aGroupImIn_appearsWithoutBeingTheOwner() = runTest {
        auth.login("demo@fulbazo.com", "demo123")
        groups.createGroup("carlos", "Los del barrio", listOf("demo"))
        groups.createGroup("carlos", "Sin demo", listOf("maria"))
        val viewModel = MessagesViewModel(inbox)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()

        val titles = viewModel.uiState.value.items.map { it.title }
        assertTrue("Los del barrio" in titles)
        assertFalse("Sin demo" in titles)
    }

    @Test
    fun loggedOut_showsNothing() = runTest {
        val viewModel = MessagesViewModel(inbox)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.items.isEmpty())
    }
}
