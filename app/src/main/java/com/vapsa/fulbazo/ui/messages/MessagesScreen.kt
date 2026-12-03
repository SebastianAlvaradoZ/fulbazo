package com.vapsa.fulbazo.ui.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.ui.components.EmptyState
import com.vapsa.fulbazo.ui.components.ErrorState
import com.vapsa.fulbazo.ui.components.LoadingState
import com.vapsa.fulbazo.ui.components.SkeletonLayout
import com.vapsa.fulbazo.ui.components.UserAvatar
import com.vapsa.fulbazo.ui.match.peru
import com.vapsa.fulbazo.ui.match.timeFormatter
import com.vapsa.fulbazo.ui.theme.Spacing
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun MessagesRoute(
    onNavigateBack: () -> Unit,
    onOpenConversation: (key: String) -> Unit,
    viewModel: MessagesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MessagesScreen(uiState, onNavigateBack, onOpenConversation)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    uiState: MessagesUiState,
    onBack: () -> Unit,
    onOpenConversation: (key: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.messages_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        when {
            uiState.isLoading -> LoadingState(contentModifier, SkeletonLayout.ROWS)
            uiState.loadFailed -> ErrorState(stringResource(R.string.messages_load_error), contentModifier.padding(Spacing.md))
            uiState.items.isEmpty() -> EmptyState(
                stringResource(R.string.messages_empty),
                contentModifier,
                iconRes = R.drawable.ic_chat,
                title = stringResource(R.string.messages_empty_title),
            )
            else -> LazyColumn(
                modifier = contentModifier.testTag(MESSAGES_LIST_TAG),
                contentPadding = PaddingValues(vertical = Spacing.sm),
            ) {
                items(uiState.items, key = { it.conversation.key }) { item ->
                    InboxRow(item, onClick = { onOpenConversation(item.conversation.key) })
                    HorizontalDivider(Modifier.padding(start = 76.dp))
                }
            }
        }
    }
}

@Composable
private fun InboxRow(item: InboxItem, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val preview = when {
        item.lastMessage == null && item.isGroup -> stringResource(R.string.messages_no_messages_group)
        item.lastMessage == null -> stringResource(R.string.messages_no_messages_friend)
        item.lastIsMine -> stringResource(R.string.messages_preview_mine, item.lastMessage)
        item.isGroup && item.lastAuthor != null -> stringResource(R.string.messages_preview_author, item.lastAuthor, item.lastMessage)
        else -> item.lastMessage
    }
    val unread = item.unreadCount > 0
    val unreadText = if (unread) pluralStringResource(R.plurals.messages_unread_description, item.unreadCount, item.unreadCount) else null
    val time = item.lastSentAt?.formatInboxTime()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = Spacing.md, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.isGroup) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_group), null, Modifier.size(26.dp), tint = scheme.onPrimaryContainer)
            }
        } else {
            UserAvatar(item.photoUri, contentDescription = null, size = 48.dp, name = item.avatarName)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (time != null) {
                    Text(
                        time,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unread) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Spacing.sm),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (unread) scheme.onSurface else scheme.onSurfaceVariant,
                    fontWeight = if (unread) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unreadText != null) {
                    Badge(
                        containerColor = scheme.primary,
                        modifier = Modifier
                            .padding(start = Spacing.sm)
                            .clearAndSetSemantics { contentDescription = unreadText },
                    ) { Text(item.unreadCount.toString()) }
                }
            }
        }
    }
}

/** Hora si es de hoy, "Ayer", o la fecha corta. */
@Composable
private fun LocalDateTime.formatInboxTime(): String {
    val today = LocalDate.now()
    return when (toLocalDate()) {
        today -> format(timeFormatter)
        today.minusDays(1) -> stringResource(R.string.chat_yesterday)
        else -> format(shortDateFormatter)
    }
}

private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", peru)

const val MESSAGES_LIST_TAG = "messages_list"
