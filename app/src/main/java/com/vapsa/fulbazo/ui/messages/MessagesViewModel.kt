package com.vapsa.fulbazo.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class MessagesUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val items: List<InboxItem> = emptyList(),
)

/** Bandeja de Mensajes: chats de grupos y privados con amigos. */
@HiltViewModel
class MessagesViewModel @Inject constructor(inbox: InboxSource) : ViewModel() {

    val uiState: StateFlow<MessagesUiState> = inbox.observe()
        .map { MessagesUiState(isLoading = false, items = it) }
        .catch { emit(MessagesUiState(isLoading = false, loadFailed = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MessagesUiState())
}

/** Total de mensajes sin leer, para el contador del ícono de Mensajes de la barra. */
@HiltViewModel
class MessagesBadgeViewModel @Inject constructor(inbox: InboxSource) : ViewModel() {

    val unreadCount: StateFlow<Int> = inbox.observe()
        .map { items -> items.sumOf { it.unreadCount } }
        .catch { emit(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}
