package com.vapsa.fulbazo.ui.messages

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.ui.match.chat.ChatError
import com.vapsa.fulbazo.ui.match.chat.MatchChatScreen

/** Chat de un grupo o privado; reutiliza la pantalla del chat del partido. */
@Composable
fun ConversationRoute(
    conversationKey: String,
    onNavigateBack: () -> Unit,
    viewModel: ConversationViewModel = hiltViewModel<ConversationViewModel, ConversationViewModel.Factory>(
        key = "conversation-$conversationKey",
    ) { factory -> factory.create(conversationKey) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val networkMessage = stringResource(R.string.error_network)
    val failedMessage = stringResource(R.string.chat_send_failed)

    LaunchedEffect(uiState.error) {
        val error = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(if (error == ChatError.NETWORK) networkMessage else failedMessage)
        viewModel.onErrorShown()
    }

    MatchChatScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onNavigateBack,
        onDraftChange = viewModel::onDraftChange,
        onSend = viewModel::send,
        onDelete = viewModel::delete,
    )
}
