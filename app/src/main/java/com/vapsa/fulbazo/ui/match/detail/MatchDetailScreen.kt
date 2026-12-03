package com.vapsa.fulbazo.ui.match.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDateTime
import java.time.ZoneId
import com.vapsa.fulbazo.ui.components.DateField
import com.vapsa.fulbazo.ui.components.TimeField
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.ui.components.BackButton
import com.vapsa.fulbazo.domain.model.PlayerSummary
import com.vapsa.fulbazo.ui.components.EmptyState
import com.vapsa.fulbazo.ui.components.ErrorState
import com.vapsa.fulbazo.ui.components.FulbazoCard
import com.vapsa.fulbazo.ui.components.LoadingState
import com.vapsa.fulbazo.ui.components.PhaseCrossfade
import com.vapsa.fulbazo.ui.components.ScreenPhase
import com.vapsa.fulbazo.ui.components.UserAvatar
import com.vapsa.fulbazo.ui.match.MatchCard
import com.vapsa.fulbazo.ui.match.teams.SharedTeamsSection
import com.vapsa.fulbazo.ui.match.teams.TeamBuilderSection
import com.vapsa.fulbazo.ui.reviews.RequestAiSummary
import com.vapsa.fulbazo.ui.theme.OnBrand
import com.vapsa.fulbazo.ui.theme.Spacing
import com.vapsa.fulbazo.ui.theme.brandGradient
import com.vapsa.fulbazo.ui.components.SkeletonLayout
import com.vapsa.fulbazo.ui.match.chat.MatchChatButton

@Composable
fun MatchDetailRoute(
    matchId: String,
    onNavigateBack: () -> Unit,
    onOpenPlayer: (playerId: String) -> Unit,
    onRatePlayers: () -> Unit,
    onOpenChat: () -> Unit = {},
    viewModel: MatchDetailViewModel = hiltViewModel<MatchDetailViewModel, MatchDetailViewModel.Factory>(
        key = "match-$matchId",
    ) { factory -> factory.create(matchId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(uiState.error) {
        val error = uiState.error ?: return@LaunchedEffect
        val text = when (error) {
            MatchDetailError.MATCH_FULL -> context.getString(R.string.match_detail_full_note)
            MatchDetailError.CLOSED -> context.getString(R.string.participation_closed)
            MatchDetailError.NETWORK -> context.getString(R.string.error_network)
            MatchDetailError.PERMISSION -> context.getString(R.string.participation_permission)
            MatchDetailError.FAILED -> context.getString(R.string.generic_error)
        }
        snackbarHostState.showSnackbar(text)
        viewModel.onErrorShown()
    }
    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        val text = when (message) {
            MatchDetailMessage.REQUEST_SENT -> context.getString(R.string.match_detail_request_sent)
            MatchDetailMessage.REQUEST_CANCELLED -> context.getString(R.string.match_detail_request_cancelled)
            MatchDetailMessage.MATCH_CANCELLED -> context.getString(R.string.match_card_cancelled)
            MatchDetailMessage.MATCH_RESCHEDULED -> context.getString(R.string.match_rescheduled)
            MatchDetailMessage.MATCH_UPDATED -> context.getString(R.string.match_description_updated)
            MatchDetailMessage.LEFT_MATCH -> context.getString(R.string.match_detail_left)
            MatchDetailMessage.MATCH_FINISHED -> context.getString(R.string.match_finished_message)
            MatchDetailMessage.MATCH_STARTED -> context.getString(R.string.match_started_message)
        }
        snackbarHostState.showSnackbar(text)
        viewModel.onMessageShown()
    }

    MatchDetailScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        actions = MatchDetailActions(
            onBack = onNavigateBack,
            onRequestToJoin = viewModel::requestToJoin,
            onCancelRequest = viewModel::cancelRequest,
            onLeave = viewModel::leaveMatch,
            onCancelMatch = viewModel::cancelMatch,
            onFinishMatch = viewModel::finishMatch,
            onStartNow = viewModel::startMatchNow,
            onEditDescription = viewModel::editDescription,
            onReschedule = viewModel::rescheduleMatch,
            onRespond = viewModel::respondToRequest,
            onOpenPlayer = onOpenPlayer,
            onRatePlayers = onRatePlayers,
        ),
        requestSummary = { playerId -> RequestAiSummary(playerId) },
        teamsSection = { TeamBuilderSection(matchId = matchId, playerCount = uiState.playersCount) },
        sharedTeamsSection = { SharedTeamsSection(matchId = matchId) },
        chatSection = { MatchChatButton(matchId = matchId, onOpenChat = onOpenChat) },
    )
}

data class MatchDetailActions(
    val onBack: () -> Unit = {},
    val onRequestToJoin: () -> Unit = {},
    val onCancelRequest: () -> Unit = {},
    val onLeave: () -> Unit = {},
    val onCancelMatch: () -> Unit = {},
    val onFinishMatch: () -> Unit = {},
    val onStartNow: () -> Unit = {},
    val onEditDescription: (String) -> Unit = {},
    val onReschedule: (LocalDateTime) -> Unit = {},
    val onRespond: (requestId: String, accept: Boolean) -> Unit = { _, _ -> },
    val onOpenPlayer: (playerId: String) -> Unit = {},
    val onRatePlayers: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchDetailScreen(
    uiState: MatchDetailUiState,
    actions: MatchDetailActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /** Resumen de IA del jugador que pide unirse (lo ve el anfitrión). */
    requestSummary: @Composable (playerId: String) -> Unit = {},
    /** "Armar equipos con IA" (solo el anfitrión). */
    teamsSection: @Composable () -> Unit = {},
    /** Botón del chat del partido (solo anfitrión y jugadores). */
    chatSection: @Composable () -> Unit = {},
    /** Equipos que compartió el anfitrión (solo anfitrión y jugadores). */
    sharedTeamsSection: @Composable () -> Unit = {},
) {
    var confirmCancellation by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmStart by remember { mutableStateOf(false) }
    var descriptionDraft by remember { mutableStateOf<String?>(null) }
    var scheduleDraft by remember { mutableStateOf<LocalDateTime?>(null) }
    scheduleDraft?.let { dateTime ->
        val now = LocalDateTime.now(ZoneId.of("America/Lima"))
        AlertDialog(
            onDismissRequest = { scheduleDraft = null },
            title = { Text(stringResource(R.string.match_reschedule)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.match_reschedule_explanation))
                    DateField(
                        value = dateTime.toLocalDate(),
                        onValueChange = { scheduleDraft = LocalDateTime.of(it, dateTime.toLocalTime()) },
                        label = stringResource(R.string.match_reschedule_date),
                        minDate = now.toLocalDate(),
                        maxDate = maxOf(now.toLocalDate().plusYears(1), dateTime.toLocalDate()),
                    )
                    TimeField(
                        value = dateTime.toLocalTime(),
                        onValueChange = { scheduleDraft = LocalDateTime.of(dateTime.toLocalDate(), it) },
                        label = stringResource(R.string.match_reschedule_time),
                    )
                    if (!dateTime.isAfter(now)) Text(
                        stringResource(R.string.match_reschedule_future),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = dateTime.isAfter(now) && dateTime != uiState.match?.dateTime,
                    onClick = {
                        scheduleDraft = null
                        actions.onReschedule(dateTime)
                    },
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { scheduleDraft = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (confirmCancellation) {
        AlertDialog(
            onDismissRequest = { confirmCancellation = false },
            title = { Text(stringResource(R.string.match_cancel_title)) },
            text = { Text(stringResource(R.string.match_cancel_explanation)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancellation = false
                    actions.onCancelMatch()
                }) { Text(stringResource(R.string.match_cancel_title)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancellation = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text(stringResource(R.string.match_start_now_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.match_start_now_explanation,
                        uiState.match?.dateTime?.format(HourFormatter).orEmpty(),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmStart = false
                    actions.onStartNow()
                }) { Text(stringResource(R.string.match_start_now_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(stringResource(R.string.match_finish_title)) },
            text = { Text(stringResource(R.string.match_finish_explanation)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmFinish = false
                    actions.onFinishMatch()
                }) { Text(stringResource(R.string.match_finish_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    descriptionDraft?.let { description ->
        AlertDialog(
            onDismissRequest = { descriptionDraft = null },
            title = { Text(stringResource(R.string.match_edit_description)) },
            text = {
                OutlinedTextField(description, { descriptionDraft = it.take(200) }, minLines = 2)
            },
            confirmButton = {
                TextButton(onClick = {
                    descriptionDraft = null
                    actions.onEditDescription(description)
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { descriptionDraft = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.match_detail_title)) },
                navigationIcon = {
                    BackButton(onClick = actions.onBack, onBrand = true)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = OnBrand,
                    navigationIconContentColor = OnBrand,
                ),
                modifier = Modifier.background(brandGradient()),
            )
        },
        // El botón principal (unirse, cancelar, salir) queda fijo abajo.
        bottomBar = {
            if (uiState.match != null && uiState.isOpenForActions && uiState.role != ViewerRole.HOST) {
                Surface(shadowElevation = 8.dp, tonalElevation = 2.dp) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    ) {
                        ViewerActions(uiState, actions)
                    }
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        val match = uiState.match
        val phase = when {
            uiState.isLoading -> ScreenPhase.LOADING
            uiState.loadFailed -> ScreenPhase.ERROR
            uiState.notFound || match == null -> ScreenPhase.EMPTY
            else -> ScreenPhase.CONTENT
        }
        PhaseCrossfade(phase) { current ->
            when (current) {
                ScreenPhase.LOADING -> LoadingState(contentModifier, SkeletonLayout.DETAIL)
                ScreenPhase.ERROR -> ErrorState(stringResource(R.string.match_detail_load_error), contentModifier)
                ScreenPhase.EMPTY -> EmptyState(
                    stringResource(R.string.match_detail_not_found),
                    contentModifier,
                    iconRes = R.drawable.ic_matches,
                    title = stringResource(R.string.state_unavailable_title),
                )
                ScreenPhase.CONTENT -> if (match != null) Box(contentModifier) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .background(brandGradient()),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { MatchCard(match) }
                    if (uiState.role == ViewerRole.HOST || uiState.role == ViewerRole.PLAYER) {
                        item { chatSection() }
                    }
                    // Todos llegaron antes: el anfitrión puede empezar sin esperar la hora.
                    if (uiState.canStartNow) {
                        item { HelperText(stringResource(R.string.match_start_now_hint)) }
                        item {
                            FilledTonalButton(
                                enabled = !uiState.isBusy,
                                onClick = { confirmStart = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.match_start_now)) }
                        }
                    }
                    val startedEarlyAt = uiState.startedEarlyAt
                    val scheduledFor = uiState.scheduledFor
                    if (startedEarlyAt != null && scheduledFor != null && !uiState.isFinished) {
                        item {
                            HelperText(
                                stringResource(
                                    R.string.match_started_early,
                                    startedEarlyAt.format(HourFormatter),
                                    scheduledFor.format(HourFormatter),
                                ),
                            )
                        }
                    }
                    // Ya empezó: el anfitrión lo cierra cuando terminen de jugar.
                    if (uiState.canFinish) {
                        item { HelperText(stringResource(R.string.match_finish_hint)) }
                        item {
                            Button(
                                enabled = !uiState.isBusy,
                                onClick = { confirmFinish = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.match_finish_title)) }
                        }
                    }
                    if (uiState.isFinished) {
                        item { HelperText(stringResource(R.string.match_detail_finished)) }
                        // Quien jugó el partido puede evaluar a sus compañeros.
                        if (uiState.role == ViewerRole.HOST || uiState.role == ViewerRole.PLAYER) {
                            item {
                                Button(onClick = actions.onRatePlayers, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.rate_open))
                                }
                            }
                        }
                    }
    
                    if (uiState.role == ViewerRole.HOST && uiState.isOpenForActions) {
                        item {
                            Column {
                                TextButton(enabled = !uiState.isBusy, onClick = { scheduleDraft = match.dateTime }) {
                                    Text(stringResource(R.string.match_reschedule))
                                }
                                TextButton(enabled = !uiState.isBusy, onClick = { descriptionDraft = match.description }) {
                                    Text(stringResource(R.string.match_edit_description))
                                }
                                TextButton(enabled = !uiState.isBusy, onClick = { confirmCancellation = true }) {
                                    Text(stringResource(R.string.match_cancel_title))
                                }
                            }
                        }
                        item {
                            SectionTitle(stringResource(R.string.match_detail_requests, uiState.pendingRequests.size))
                        }
                        if (uiState.isFull && uiState.pendingRequests.isNotEmpty()) {
                            item { HelperText(stringResource(R.string.match_detail_full_note)) }
                        }
                        if (uiState.pendingRequests.isEmpty()) {
                            item { HelperText(stringResource(R.string.match_detail_no_requests)) }
                        }
                        items(uiState.pendingRequests, key = { it.requestId }) { request ->
                            RequestCard(
                                modifier = Modifier.animateItem(),
                                request = request,
                                busy = request.requestId in uiState.busyRequestIds,
                                canAccept = !uiState.isFull,
                                onRespond = actions.onRespond,
                                onOpenPlayer = actions.onOpenPlayer,
                                summary = { requestSummary(request.player.id) },
                            )
                        }
                        item { teamsSection() }
                    }
                    if (uiState.role == ViewerRole.HOST || uiState.role == ViewerRole.PLAYER) {
                        item { sharedTeamsSection() }
                    }

                    item { HorizontalDivider() }
                    item {
                        SectionTitle(stringResource(R.string.match_detail_players, uiState.playersCount, match.slots))
                    }
                    item {
                        FulbazoCard(modifier = Modifier.fillMaxWidth()) {
                            PlayersGrid(uiState.players, onOpenPlayer = actions.onOpenPlayer)
                        }
                    }
                }
                }
            }
        }
    }
}

/** Jugadores inscritos en una grilla de tres columnas: avatar, apodo y si es el anfitrión. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayersGrid(players: List<PlayerItem>, onOpenPlayer: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(Spacing.sm)) {
        val tileWidth = maxWidth / if (maxWidth < 320.dp) 2 else 3
        FlowRow(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            players.forEach { item ->
                Column(
                    modifier = Modifier
                        .width(tileWidth)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { onOpenPlayer(item.player.id) }
                        .padding(horizontal = Spacing.xs, vertical = Spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    UserAvatar(
                        photoUri = item.player.photoUri,
                        contentDescription = null,
                        size = 56.dp,
                        name = item.player.fullName,
                    )
                    Text(
                        item.player.nickname,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.isHost) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ) {
                            Text(
                                stringResource(R.string.match_detail_host_tag),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Botón principal según la relación del usuario con el partido. */
@Composable
private fun ViewerActions(uiState: MatchDetailUiState, actions: MatchDetailActions) {
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val busy = uiState.isBusy

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (uiState.role) {
            ViewerRole.HOST -> Unit
            ViewerRole.PLAYER -> {
                HelperText(stringResource(R.string.match_detail_you_joined))
                OutlinedButton(onClick = { confirmLeave = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.match_detail_leave))
                }
            }
            ViewerRole.REQUEST_PENDING -> {
                HelperText(stringResource(R.string.match_detail_request_pending))
                OutlinedButton(onClick = actions.onCancelRequest, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.match_detail_cancel_request))
                }
            }
            ViewerRole.REQUEST_REJECTED -> HelperText(stringResource(R.string.match_detail_request_rejected))
            ViewerRole.NONE -> Button(
                onClick = actions.onRequestToJoin,
                enabled = !busy && !uiState.isFull,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                when {
                    busy -> CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    uiState.isFull -> Text(stringResource(R.string.match_detail_full))
                    else -> Text(stringResource(R.string.match_detail_request_join))
                }
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.match_detail_leave_title)) },
            text = { Text(stringResource(R.string.match_detail_leave_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    actions.onLeave()
                }) { Text(stringResource(R.string.match_detail_leave)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun RequestCard(
    request: PendingRequestItem,
    modifier: Modifier = Modifier,
    busy: Boolean,
    canAccept: Boolean,
    onRespond: (String, Boolean) -> Unit,
    onOpenPlayer: (String) -> Unit,
    summary: @Composable () -> Unit = {},
) {
    FulbazoCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PlayerRow(
                request.player,
                subtitle = stringResource(R.string.match_detail_wants_to_join),
                onClick = { onOpenPlayer(request.player.id) },
            )
            summary()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = { onRespond(request.requestId, false) }, enabled = !busy) {
                    Text(stringResource(R.string.action_decline))
                }
                Button(onClick = { onRespond(request.requestId, true) }, enabled = !busy && canAccept) {
                    Text(stringResource(R.string.action_accept))
                }
            }
        }
    }
}

@Composable
private fun PlayerRow(
    player: PlayerSummary,
    subtitle: String = "${player.fullName} · ${player.district}",
    onClick: () -> Unit = {},
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(photoUri = player.photoUri, contentDescription = null, size = 44.dp, name = player.fullName)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(player.nickname, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailing()
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun HelperText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val HourFormatter: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
