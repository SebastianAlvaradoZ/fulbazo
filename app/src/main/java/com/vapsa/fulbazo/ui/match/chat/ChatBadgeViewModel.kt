package com.vapsa.fulbazo.ui.match.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.ChatReadRepository
import com.vapsa.fulbazo.domain.repository.ChatRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Mensajes nuevos del chat (de otros jugadores, después de la última lectura). El
 * detalle solo lo crea para quien juega el partido.
 */
@HiltViewModel(assistedFactory = ChatBadgeViewModel.Factory::class)
class ChatBadgeViewModel @AssistedInject constructor(
    @Assisted matchId: String,
    authRepository: AuthRepository,
    chatRepository: ChatRepository,
    readRepository: ChatReadRepository,
) : ViewModel() {

    private val userId = authRepository.currentUser.value?.id

    val unreadCount: StateFlow<Int> = combine(
        chatRepository.observeMessages(matchId),
        readRepository.observeLastRead(matchId),
    ) { messages, lastRead ->
        messages.count { it.authorId != userId && (lastRead == null || it.sentAt.isAfter(lastRead)) }
    }
        .catch { emit(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    @AssistedFactory
    interface Factory {
        fun create(matchId: String): ChatBadgeViewModel
    }
}
