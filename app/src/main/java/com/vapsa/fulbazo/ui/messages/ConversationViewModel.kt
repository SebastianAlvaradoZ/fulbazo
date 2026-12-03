package com.vapsa.fulbazo.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.domain.model.Conversation
import com.vapsa.fulbazo.domain.model.PlayerSummary
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.ChatReadRepository
import com.vapsa.fulbazo.domain.repository.ConversationRepository
import com.vapsa.fulbazo.domain.repository.FriendRepository
import com.vapsa.fulbazo.domain.repository.GroupRepository
import com.vapsa.fulbazo.domain.repository.NoConnectionException
import com.vapsa.fulbazo.domain.repository.PlayerRepository
import com.vapsa.fulbazo.ui.match.chat.ChatEntry
import com.vapsa.fulbazo.ui.match.chat.ChatError
import com.vapsa.fulbazo.ui.match.chat.MatchChatUiState
import com.vapsa.fulbazo.ui.match.chat.buildEntries
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Chat de un grupo o privado con un amigo. Usa la misma pantalla que el chat del
 * partido. Solo entran los del grupo o, en un privado, los dos amigos; al ver los
 * mensajes los marca como leídos para la bandeja.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = ConversationViewModel.Factory::class)
class ConversationViewModel @AssistedInject constructor(
    @Assisted conversationKey: String,
    authRepository: AuthRepository,
    groupRepository: GroupRepository,
    friendRepository: FriendRepository,
    playerRepository: PlayerRepository,
    private val conversationRepository: ConversationRepository,
    private val readRepository: ChatReadRepository,
) : ViewModel() {

    private val conversation: Conversation? = Conversation.fromKey(conversationKey)
    private val userId: String? = authRepository.currentUser.value?.id

    private val draft = MutableStateFlow("")
    private val isSending = MutableStateFlow(false)
    private val error = MutableStateFlow<ChatError?>(null)

    private val players = playerRepository.observePlayers()

    /** Nombre y personas del chat; `null` si no soy parte de él. */
    private val header: Flow<Header?> = when {
        userId == null || conversation == null -> flowOf(null)
        conversation is Conversation.Group -> combine(
            groupRepository.observeGroupsWithMember(userId),
            players,
        ) { groups, players ->
            groups.firstOrNull { it.id == conversation.groupId }?.let { group ->
                val others = (listOf(group.ownerId) + group.memberIds).distinct().filter { it != userId }
                Header(group.name, others.mapNotNull { players[it]?.nickname }.joinToString(", "))
            }
        }
        conversation is Conversation.Direct -> {
            val friendId = conversation.otherThan(userId)
            if (friendId == null || userId !in conversation.memberIds) {
                flowOf(null)
            } else {
                combine(friendRepository.observeFriendIds(userId), players) { friends, players ->
                    val friend = players[friendId]
                    if (friendId !in friends || friend == null) null else Header(friend.nickname, friend.fullName)
                }
            }
        }
        else -> flowOf(null)
    }.distinctUntilChanged()

    /** Los mensajes solo se piden si soy del chat (si no, Firestore los niega). */
    private val messages: Flow<List<ChatMessage>> = header
        .map { it != null }
        .distinctUntilChanged()
        .flatMapLatest { member ->
            if (member && conversation != null) conversationRepository.observeMessages(conversation) else flowOf(emptyList())
        }
        .onEach { list -> list.lastOrNull()?.let { readRepository.markRead(conversationKey, it.sentAt) } }

    private val content = combine(header, players, messages) { header, players: Map<String, PlayerSummary>, messages ->
        if (header == null || userId == null) {
            MatchChatUiState(isLoading = false, notMember = true, isConversation = true)
        } else {
            MatchChatUiState(
                isLoading = false,
                isConversation = true,
                title = header.title,
                subtitle = header.subtitle,
                entries = buildEntries(messages, players, userId),
            )
        }
    }

    val uiState: StateFlow<MatchChatUiState> = combine(content, draft, isSending, error) { state, text, sending, currentError ->
        state.copy(draft = text, isSending = sending, error = currentError)
    }
        .catch { emit(MatchChatUiState(isLoading = false, loadFailed = true, isConversation = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MatchChatUiState(isConversation = true))

    fun onDraftChange(text: String) {
        draft.value = text.take(ChatMessage.MAX_LENGTH)
    }

    fun send() {
        val author = userId ?: return
        val target = conversation ?: return
        val text = draft.value.trim()
        if (!uiState.value.canWrite || text.isEmpty() || isSending.value) return
        isSending.value = true
        viewModelScope.launch {
            conversationRepository.sendMessage(target, author, text)
                .onSuccess { draft.value = "" }
                .onFailure { error.value = if (it is NoConnectionException) ChatError.NETWORK else ChatError.FAILED }
            isSending.value = false
        }
    }

    /** Solo los mensajes propios. */
    fun delete(messageId: String) {
        val target = conversation ?: return
        val mine = uiState.value.entries.any { it is ChatEntry.Message && it.id == messageId && it.isMine }
        if (!mine) return
        viewModelScope.launch {
            conversationRepository.deleteMessage(target, messageId)
                .onFailure { error.value = if (it is NoConnectionException) ChatError.NETWORK else ChatError.FAILED }
        }
    }

    fun onErrorShown() {
        error.update { null }
    }

    private data class Header(val title: String, val subtitle: String)

    @AssistedFactory
    interface Factory {
        fun create(conversationKey: String): ConversationViewModel
    }
}
