package com.vapsa.fulbazo.ui.match.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.ChatMessage
import com.vapsa.fulbazo.ui.components.EmptyState
import com.vapsa.fulbazo.ui.components.ErrorState
import com.vapsa.fulbazo.ui.components.LoadingState
import com.vapsa.fulbazo.ui.components.SkeletonLayout
import com.vapsa.fulbazo.ui.components.UserAvatar
import com.vapsa.fulbazo.ui.match.formatMatchDate
import com.vapsa.fulbazo.ui.match.peru
import com.vapsa.fulbazo.ui.match.timeFormatter
import com.vapsa.fulbazo.ui.theme.Spacing
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun MatchChatRoute(
    matchId: String,
    onNavigateBack: () -> Unit,
    viewModel: MatchChatViewModel = hiltViewModel<MatchChatViewModel, MatchChatViewModel.Factory>(
        key = "chat-$matchId",
    ) { factory -> factory.create(matchId) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchChatScreen(
    uiState: MatchChatUiState,
    onBack: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onDelete: (messageId: String) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        if (uiState.isConversation) {
                            Text(uiState.title.ifEmpty { stringResource(R.string.messages_title) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (uiState.subtitle.isNotEmpty()) {
                                Text(
                                    text = uiState.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(stringResource(R.string.chat_title), maxLines = 1)
                        }
                        if (!uiState.isConversation && uiState.courtName.isNotEmpty()) {
                            Text(
                                text = listOfNotNull(uiState.courtName, uiState.matchDateTime?.formatMatchDate()).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
        bottomBar = {
            if (!uiState.isLoading && !uiState.notMember && !uiState.loadFailed) {
                ChatInput(uiState, onDraftChange, onSend)
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        when {
            uiState.isLoading -> LoadingState(contentModifier, SkeletonLayout.ROWS)
            uiState.loadFailed -> ErrorState(stringResource(R.string.chat_load_error), contentModifier.padding(Spacing.md))
            uiState.notMember -> EmptyState(
                stringResource(if (uiState.isConversation) R.string.conversation_not_member else R.string.chat_not_member),
                contentModifier,
                iconRes = R.drawable.ic_group,
                title = stringResource(if (uiState.isConversation) R.string.messages_title else R.string.chat_title),
            )
            uiState.isEmpty -> EmptyState(
                stringResource(if (uiState.isConversation) R.string.conversation_empty else R.string.chat_empty),
                contentModifier,
                iconRes = R.drawable.ic_sports_soccer,
                title = stringResource(R.string.chat_empty_title),
            )
            else -> LazyColumn(
                modifier = contentModifier.testTag(CHAT_LIST_TAG),
                // Lo más nuevo abajo y pegado al campo de texto, como en cualquier chat.
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
            ) {
                items(uiState.entries.asReversed(), key = { it.key }) { entry ->
                    when (entry) {
                        is ChatEntry.DayHeader -> DayHeader(entry.date)
                        is ChatEntry.Message -> MessageBubble(entry, onLongPress = { deleting = entry.id })
                    }
                }
            }
        }
    }

    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.chat_delete_title)) },
            text = { Text(stringResource(R.string.chat_delete_text)) },
            confirmButton = {
                TextButton(onClick = { onDelete(id); deleting = null }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun DayHeader(date: LocalDate) {
    val today = LocalDate.now()
    val label = when (date) {
        today -> stringResource(R.string.chat_today)
        today.minusDays(1) -> stringResource(R.string.chat_yesterday)
        else -> date.format(dayFormatter).replaceFirstChar { it.titlecase(peru) }
    }
    Box(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(message: ChatEntry.Message, onLongPress: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val name = message.author?.nickname ?: stringResource(R.string.chat_unknown_player)
    val time = message.sentAt.format(timeFormatter)
    val spoken = if (message.isMine) {
        stringResource(R.string.chat_message_mine_description, message.text, time)
    } else {
        stringResource(R.string.chat_message_description, name, message.text, time)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (message.showAuthor) Spacing.sm else 0.dp),
        horizontalArrangement = if (message.isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!message.isMine) {
            // Espacio del avatar: solo se dibuja en el primer mensaje del grupo.
            Box(Modifier.size(32.dp)) {
                if (message.showAuthor) {
                    UserAvatar(
                        message.author?.photoUri,
                        contentDescription = null,
                        size = 32.dp,
                        // Mismas iniciales que en el resto de la app (nombre completo).
                        name = message.author?.fullName?.ifBlank { null } ?: message.author?.nickname,
                    )
                }
            }
            Spacer(Modifier.size(Spacing.sm))
        }
        Surface(
            color = if (message.isMine) scheme.primary else scheme.surfaceContainerHigh,
            contentColor = if (message.isMine) scheme.onPrimary else scheme.onSurface,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isMine) 18.dp else 4.dp,
                bottomEnd = if (message.isMine) 4.dp else 18.dp,
            ),
            modifier = Modifier
                .widthIn(max = 280.dp)
                .semantics { contentDescription = spoken }
                .then(
                    if (message.isMine) Modifier.combinedClickable(onClick = {}, onLongClick = onLongPress) else Modifier,
                ),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (message.showAuthor && !message.isMine) {
                    Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = scheme.primary)
                }
                Text(message.text, style = MaterialTheme.typography.bodyMedium)
                Text(
                    time,
                    style = MaterialTheme.typography.labelSmall,
                    color = (if (message.isMine) scheme.onPrimary else scheme.onSurfaceVariant).copy(alpha = 0.8f),
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

/** Campo para escribir; si el partido ya no admite mensajes, un aviso en su lugar. */
@Composable
private fun ChatInput(uiState: MatchChatUiState, onDraftChange: (String) -> Unit, onSend: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding(),
    ) {
        val closed = uiState.closedReason
        if (closed != null) {
            Text(
                stringResource(if (closed == ChatClosedReason.CANCELLED) R.string.chat_closed_cancelled else R.string.chat_closed_finished),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(Spacing.md),
            )
            return@Surface
        }
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            val remaining = ChatMessage.MAX_LENGTH - uiState.draft.length
            OutlinedTextField(
                value = uiState.draft,
                onValueChange = onDraftChange,
                placeholder = { Text(stringResource(R.string.chat_placeholder)) },
                supportingText = if (remaining <= 50) {
                    { Text(pluralStringResource(R.plurals.chat_remaining, remaining, remaining)) }
                } else {
                    null
                },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f),
            )
            FilledIconButton(onClick = onSend, enabled = uiState.canSend, modifier = Modifier.size(48.dp)) {
                if (uiState.isSending) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(painterResource(R.drawable.ic_send), contentDescription = stringResource(R.string.chat_send))
                }
            }
        }
    }
}

private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", peru)

const val CHAT_LIST_TAG = "chat_list"
