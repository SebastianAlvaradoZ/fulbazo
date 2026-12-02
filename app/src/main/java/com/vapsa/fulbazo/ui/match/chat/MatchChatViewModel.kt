package com.vapsa.fulbazo.ui.match.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.domain.model.PlayerSummary
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.ChatReadRepository
import com.vapsa.fulbazo.domain.repository.ChatRepository
import com.vapsa.fulbazo.domain.repository.CourtRepository
import com.vapsa.fulbazo.domain.repository.MatchRepository
import com.vapsa.fulbazo.domain.repository.NoConnectionException
import com.vapsa.fulbazo.domain.repository.PlayerRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.time.LocalDateTime

/**
 * Chat de un partido. Solo lo ven el anfitrión y los jugadores inscritos; se puede
 * escribir hasta que el partido termina o se cancela. Al ver los mensajes, los marca
 * como leídos para el contador del detalle.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = MatchChatViewModel.Factory::class)
class MatchChatViewModel(
    private val matchId: String,
    authRepository: AuthRepository,
    matchRepository: MatchRepository,
    courtRepository: CourtRepository,
    playerRepository: PlayerRepository,
    private val chatRepository: ChatRepository,
    private val readRepository: ChatReadRepository,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
) : ViewModel() {

    @AssistedInject constructor(
        @Assisted matchId: String,
        authRepository: AuthRepository,
        matchRepository: MatchRepository,
        courtRepository: CourtRepository,
        playerRepository: PlayerRepository,
        chatRepository: ChatRepository,
        readRepository: ChatReadRepository,
    ) : this(matchId, authRepository, matchRepository, courtRepository, playerRepository, chatRepository, readRepository, { LocalDateTime.now() })

    private val userId: String? = authRepository.currentUser.value?.id

    private val draft = MutableStateFlow("")
    private val isSending = MutableStateFlow(false)
    private val error = MutableStateFlow<ChatError?>(null)

    private val match = matchRepository.observeMatches()
        .map { list -> list.firstOrNull { it.id == matchId } }
        .distinctUntilChanged()

    /** Los mensajes solo se piden si soy del partido (si no, Firestore los niega). */
    private val messages = match
        .map { it != null && userId != null && userId in it.playerIds }
        .distinctUntilChanged()
        .flatMapLatest { member -> if (member) chatRepository.observeMessages(matchId) else flowOf(emptyList()) }
        .onEach { list -> list.lastOrNull()?.let { readRepository.markRead(matchId, it.sentAt) } }

    private val content = combine(
        match,
        courtRepository.observeCourts(),
        playerRepository.observePlayers(),
        messages,
    ) { match, courts, players, messages ->
        if (match == null || userId == null || userId !in match.playerIds) {
            MatchChatUiState(isLoading = false, notMember = true)
        } else {
            MatchChatUiState(
                isLoading = false,
                courtName = courts.firstOrNull { it.id == match.courtId }?.name ?: match.courtId,
                matchDateTime = match.dateTime,
                entries = buildEntries(messages, players, userId),
                closedReason = match.closedReason(),
            )
        }
    }

    val uiState: StateFlow<MatchChatUiState> = combine(content, draft, isSending, error) { state, text, sending, currentError ->
        state.copy(draft = text, isSending = sending, error = currentError)
    }
        .catch { emit(MatchChatUiState(isLoading = false, loadFailed = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MatchChatUiState())

    fun onDraftChange(text: String) {
        draft.value = text.take(ChatMessage.MAX_LENGTH)
    }

    fun send() {
        val author = userId ?: return
        val text = draft.value.trim()
        if (!uiState.value.canWrite || text.isEmpty() || isSending.value) return
        isSending.value = true
        viewModelScope.launch {
            chatRepository.sendMessage(matchId, author, text)
                .onSuccess { draft.value = "" }
                .onFailure { error.value = if (it is NoConnectionException) ChatError.NETWORK else ChatError.FAILED }
            isSending.value = false
        }
    }

    /** Solo los mensajes propios. */
    fun delete(messageId: String) {
        val mine = uiState.value.entries.any { it is ChatEntry.Message && it.id == messageId && it.isMine }
        if (!mine) return
        viewModelScope.launch {
            chatRepository.deleteMessage(matchId, messageId)
                .onFailure { error.value = if (it is NoConnectionException) ChatError.NETWORK else ChatError.FAILED }
        }
    }

    fun onErrorShown() {
        error.update { null }
    }

    private fun Match.closedReason(): ChatClosedReason? = when {
        status == MatchStatus.CANCELLED -> ChatClosedReason.CANCELLED
        isFinishedAt(now()) -> ChatClosedReason.FINISHED
        else -> null
    }

    @AssistedFactory
    interface Factory {
        fun create(matchId: String): MatchChatViewModel
    }
}

/** Agrega un separador cada día y marca dónde empieza cada grupo de mensajes del mismo autor. */
internal fun buildEntries(
    messages: List<ChatMessage>,
    players: Map<String, PlayerSummary>,
    myId: String,
): List<ChatEntry> = buildList {
    var previous: ChatMessage? = null
    for (message in messages.sortedBy { it.sentAt }) {
        val newDay = previous?.sentAt?.toLocalDate() != message.sentAt.toLocalDate()
        if (newDay) add(ChatEntry.DayHeader(message.sentAt.toLocalDate()))
        add(
            ChatEntry.Message(
                id = message.id,
                text = message.text,
                sentAt = message.sentAt,
                author = players[message.authorId],
                isMine = message.authorId == myId,
                showAuthor = newDay || previous?.authorId != message.authorId,
            ),
        )
        previous = message
    }
}
