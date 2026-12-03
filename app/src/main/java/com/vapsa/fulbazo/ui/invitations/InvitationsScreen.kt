package com.vapsa.fulbazo.ui.invitations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import com.vapsa.fulbazo.ui.components.BackButton
import com.vapsa.fulbazo.domain.model.InvitationStatus
import com.vapsa.fulbazo.ui.components.EmptyState
import com.vapsa.fulbazo.ui.components.ErrorState
import com.vapsa.fulbazo.ui.components.FulbazoCard
import com.vapsa.fulbazo.ui.components.LoadingState
import com.vapsa.fulbazo.ui.components.PhaseCrossfade
import com.vapsa.fulbazo.ui.components.ScreenPhase
import com.vapsa.fulbazo.ui.match.MatchCard

@Composable
fun InvitationsRoute(
    onNavigateBack: () -> Unit,
    viewModel: InvitationsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val fullMessage = stringResource(R.string.invitations_match_full)
    val genericMessage = stringResource(R.string.generic_error)
    val closedMessage = stringResource(R.string.participation_closed)
    val networkMessage = stringResource(R.string.error_network)
    val permissionMessage = stringResource(R.string.participation_permission)

    LaunchedEffect(uiState.actionError) {
        val error = uiState.actionError ?: return@LaunchedEffect
        val message = when (error) {
            InvitationActionError.MATCH_FULL -> fullMessage
            InvitationActionError.CLOSED -> closedMessage
            InvitationActionError.NETWORK -> networkMessage
            InvitationActionError.PERMISSION -> permissionMessage
            InvitationActionError.FAILED -> genericMessage
        }
        snackbarHostState.showSnackbar(message)
        viewModel.onErrorShown()
    }

    InvitationsScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onNavigateBack,
        onRespond = viewModel::respond,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvitationsScreen(
    uiState: InvitationsUiState,
    onBack: () -> Unit,
    onRespond: (invitationId: String, accept: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.invitations_title)) },
                navigationIcon = {
                    BackButton(onClick = onBack)
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        val phase = when {
            uiState.isLoading -> ScreenPhase.LOADING
            uiState.loadFailed -> ScreenPhase.ERROR
            uiState.isEmpty -> ScreenPhase.EMPTY
            else -> ScreenPhase.CONTENT
        }
        PhaseCrossfade(phase) { current ->
            when (current) {
                ScreenPhase.LOADING -> LoadingState(contentModifier)
                ScreenPhase.ERROR -> ErrorState(stringResource(R.string.invitations_load_error), contentModifier)
                ScreenPhase.EMPTY, ScreenPhase.CONTENT -> LazyColumn(
                    modifier = contentModifier,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { InvitationSummary(uiState.pending.size) }
                    if (current == ScreenPhase.EMPTY) {
                        item {
                            EmptyState(
                                stringResource(R.string.invitations_empty),
                                Modifier.fillMaxWidth(),
                                iconRes = R.drawable.ic_notifications,
                            )
                        }
                        item { InvitationHint() }
                        item {
                            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                                Icon(painterResource(R.drawable.ic_arrow_back), null, Modifier.size(18.dp))
                                Text(stringResource(R.string.action_back), modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                    if (uiState.pending.isNotEmpty()) {
                        item { SectionTitle(stringResource(R.string.invitations_pending)) }
                        item {
                            Text(
                                stringResource(R.string.invitations_swipe_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(uiState.pending, key = { it.invitationId }) { item ->
                            val busy = item.invitationId in uiState.busyIds
                            if (item.match == null || busy) {
                                InvitationCard(item, busy, onRespond, Modifier.animateItem())
                            } else {
                                SwipeToRespond(
                                    onAccept = { onRespond(item.invitationId, true) },
                                    onDecline = { onRespond(item.invitationId, false) },
                                    modifier = Modifier.animateItem(),
                                ) {
                                    InvitationCard(item, busy, onRespond)
                                }
                            }
                        }
                    }
                    if (uiState.answered.isNotEmpty()) {
                        item { SectionTitle(stringResource(R.string.invitations_answered)) }
                        items(uiState.answered, key = { it.invitationId }) { item ->
                            InvitationCard(item, busy = false, onRespond = onRespond, modifier = Modifier.animateItem())
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tarjeta deslizable: a la derecha acepta y a la izquierda rechaza. Los botones
 * siguen ahí para quien prefiera tocar (y para los lectores de pantalla).
 */
@Composable
private fun SwipeToRespond(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> onAccept()
                SwipeToDismissBoxValue.EndToStart -> onDecline()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            // Vuelve a su lugar; la invitación pasa sola a "Respondidas".
            scope.launch { state.snapTo(SwipeToDismissBoxValue.Settled) }
        },
        backgroundContent = {
            val accepting = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val scheme = MaterialTheme.colorScheme
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = 36.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(if (accepting) scheme.primary else scheme.error)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (accepting) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Text(
                    stringResource(if (accepting) R.string.action_accept else R.string.action_decline),
                    color = if (accepting) scheme.onPrimary else scheme.onError,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    ) { content() }
}

@Composable
private fun InvitationCard(
    item: InvitationItem,
    busy: Boolean,
    onRespond: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Mantener el contenido de cada invitación en una sola columna.
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InvitationCardContent(item, busy, onRespond)
    }
}

@Composable
private fun InvitationCardContent(
    item: InvitationItem,
    busy: Boolean,
    onRespond: (String, Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(R.drawable.ic_notifications), null,
            modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(R.string.invitations_from, item.fromNickname),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
    }
    val match = item.match
    if (match == null) {
        FulbazoCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.invitations_match_gone), Modifier.padding(16.dp))
        }
        return
    }
    MatchCard(match) {
        when (item.status) {
            InvitationStatus.PENDING -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                OutlinedButton(
                    onClick = { onRespond(item.invitationId, false) },
                    enabled = !busy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_decline))
                }
                Button(
                    onClick = { onRespond(item.invitationId, true) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_accept))
                }
            }
            InvitationStatus.ACCEPTED -> StatusText(stringResource(R.string.invitations_accepted), accepted = true)
            InvitationStatus.CANCELLED -> StatusText(stringResource(R.string.match_card_cancelled), accepted = false)
            InvitationStatus.DECLINED -> StatusText(stringResource(R.string.invitations_declined), accepted = false)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun StatusText(text: String, accepted: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (accepted) colors.primaryContainer else colors.errorContainer,
        contentColor = if (accepted) colors.onPrimaryContainer else colors.onErrorContainer,
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}

// El resumen utiliza la cantidad real de invitaciones pendientes.
@Composable
private fun InvitationSummary(pending: Int) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.primary, contentColor = colors.onPrimary),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.invitations_banner_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.invitations_banner_subtitle), style = MaterialTheme.typography.bodyMedium)
                }
                Icon(painterResource(R.drawable.ic_notifications), null, Modifier.size(36.dp))
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(R.drawable.ic_notifications), null, Modifier.size(22.dp))
                    Text(pending.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.invitations_pending_label), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun InvitationHint() {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.invitations_hint_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.invitations_hint_text),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}
