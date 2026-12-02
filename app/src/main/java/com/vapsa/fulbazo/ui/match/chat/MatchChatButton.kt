package com.vapsa.fulbazo.ui.match.chat

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R

/** Botón "Chat del partido" del detalle, con los mensajes nuevos. */
@Composable
fun MatchChatButton(
    matchId: String,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChatBadgeViewModel = hiltViewModel<ChatBadgeViewModel, ChatBadgeViewModel.Factory>(
        key = "chat-badge-$matchId",
    ) { factory -> factory.create(matchId) },
) {
    val unread by viewModel.unreadCount.collectAsStateWithLifecycle()
    val label = stringResource(R.string.chat_open)
    val description = if (unread > 0) pluralStringResource(R.plurals.chat_unread, unread, unread) else label
    FilledTonalButton(
        onClick = onOpenChat,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
    ) {
        Icon(painterResource(R.drawable.ic_chat), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(label)
        if (unread > 0) {
            Spacer(Modifier.size(8.dp))
            Badge { Text(if (unread > 99) "99+" else unread.toString()) }
        }
    }
}
