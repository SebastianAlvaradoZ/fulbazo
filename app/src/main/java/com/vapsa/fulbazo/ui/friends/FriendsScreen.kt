package com.vapsa.fulbazo.ui.friends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.Conversation
import com.vapsa.fulbazo.domain.model.PlayerRelation
import com.vapsa.fulbazo.domain.model.PlayerSummary
import com.vapsa.fulbazo.ui.components.EmptyState
import com.vapsa.fulbazo.ui.components.FulbazoCard
import com.vapsa.fulbazo.ui.components.LoadingState
import com.vapsa.fulbazo.ui.components.UserAvatar
import androidx.compose.ui.res.pluralStringResource
import com.vapsa.fulbazo.ui.theme.brandGradient
import com.vapsa.fulbazo.ui.components.SkeletonLayout

@Composable
fun FriendsRoute(
    onOpenGroup: (groupId: String?) -> Unit,
    onOpenPlayer: (playerId: String) -> Unit,
    onOpenConversation: (key: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FriendsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = stringResource(R.string.generic_error)

    LaunchedEffect(uiState.actionFailed, errorMessage) {
        if (uiState.actionFailed) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.onErrorShown()
        }
    }

    Box(modifier.fillMaxSize()) {
        FriendsScreen(
            uiState = uiState,
            actions = FriendsActions(
                onQueryChange = viewModel::onQueryChange,
                onSendRequest = viewModel::sendRequest,
                onRespond = viewModel::respondToRequest,
                onRemoveFriend = viewModel::removeFriend,
                onOpenGroup = onOpenGroup,
                onOpenPlayer = onOpenPlayer,
                onMessageFriend = { friendId -> viewModel.directChatKey(friendId)?.let(onOpenConversation) },
                onOpenGroupChat = { groupId -> onOpenConversation(Conversation.Group(groupId).key) },
            ),
        )
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

data class FriendsActions(
    val onQueryChange: (String) -> Unit = {},
    val onSendRequest: (String) -> Unit = {},
    val onRespond: (requestId: String, accept: Boolean) -> Unit = { _, _ -> },
    val onRemoveFriend: (String) -> Unit = {},
    val onOpenGroup: (groupId: String?) -> Unit = {},
    val onOpenPlayer: (playerId: String) -> Unit = {},
    val onMessageFriend: (friendId: String) -> Unit = {},
    val onOpenGroupChat: (groupId: String) -> Unit = {},
)

@Composable
fun FriendsScreen(
    uiState: FriendsUiState,
    actions: FriendsActions,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val searchFocus = remember { FocusRequester() }

    Column(modifier.fillMaxSize()) {
        // El encabezado se oculta al buscar para dar espacio a los resultados.
        if (!uiState.isSearchActive) {
            CommunityBanner(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        SearchField(
            query = uiState.query,
            onQueryChange = actions.onQueryChange,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .focusRequester(searchFocus),
        )
        when {
            uiState.isLoading -> LoadingState(Modifier.fillMaxWidth(), SkeletonLayout.ROWS)
            uiState.isSearchActive -> SearchResults(uiState, actions)
            else -> {
                // Las tarjetas reemplazan las pestañas: una sola navegación y un contador por sección.
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CommunitySection(stringResource(R.string.friends_section_friends), uiState.friends.size, R.drawable.ic_group,
                        selectedTab == 0, { selectedTab = 0 }, Modifier.weight(1f))
                    CommunitySection(stringResource(R.string.friends_section_requests), uiState.incomingRequests.size, R.drawable.ic_person_add,
                        selectedTab == 1, { selectedTab = 1 }, Modifier.weight(1f), highlightPending = true)
                    CommunitySection(stringResource(R.string.friends_section_groups), uiState.groups.size, R.drawable.ic_group,
                        selectedTab == 2, { selectedTab = 2 }, Modifier.weight(1f))
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when (selectedTab) {
                        0 -> FriendsList(uiState, actions, onSearch = { searchFocus.requestFocus() })
                        1 -> RequestsList(uiState, actions)
                        else -> GroupsList(uiState, actions)
                    }
                }
            }
        }
    }
}

// Fondo de cancha dibujado en Compose; no necesita imágenes ni bibliotecas externas.
@Composable
private fun CommunityBanner(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.fillMaxWidth().clip(shape).background(
            brandGradient()
        ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val ink = Color.White.copy(alpha = 0.19f)
            val left = size.width * .66f
            val top = size.height * .10f
            val w = size.width * .32f
            val h = size.height * .80f
            val stroke = 1.5.dp.toPx()
            drawRect(ink, Offset(left, top), Size(w, h), style = Stroke(stroke))
            drawLine(ink, Offset(left + w / 2, top), Offset(left + w / 2, top + h), stroke)
            drawCircle(ink, radius = minOf(w, h) * .22f,
                center = Offset(left + w / 2, top + h / 2), style = Stroke(stroke))
            drawRect(ink, Offset(left + w * .76f, top + h * .24f),
                Size(w * .24f, h * .52f), style = Stroke(stroke))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.friends_banner_title), style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = Color.White)
            Text(stringResource(R.string.friends_banner_subtitle),
                style = MaterialTheme.typography.bodySmall, color = Color.White)
        }
    }
}

@Composable
private fun CommunitySection(
    label: String,
    count: Int,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Resalta en naranja el contador cuando hay pendientes (solicitudes). */
    highlightPending: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val accent = if (highlightPending && count > 0 && !selected) colors.tertiary else colors.primary
    Column(
        modifier = modifier.clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surface)
            .border(1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .heightIn(min = 76.dp)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(19.dp), tint = accent)
            Text(count.toString(), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = accent)
        }
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.onPrimaryContainer else colors.onSurface,
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        placeholder = { Text(stringResource(R.string.friends_search_hint)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.friends_clear_search))
                }
            }
        },
    )
}

@Composable
private fun SearchResults(uiState: FriendsUiState, actions: FriendsActions) {
    when {
        uiState.isSearching -> LoadingState(Modifier.fillMaxWidth(), SkeletonLayout.ROWS)
        uiState.searchResults.isEmpty() -> EmptyState(stringResource(R.string.friends_search_empty))
        else -> PlayerLazyList(uiState.searchResults.map { it.player }, actions.onOpenPlayer) { player ->
            val relation = uiState.searchResults.first { it.player.id == player.id }.relation
            val busy = player.id in uiState.busyIds
            when (relation) {
                PlayerRelation.NONE -> Button(onClick = { actions.onSendRequest(player.id) }, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_person_add), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.friends_add))
                }
                PlayerRelation.REQUEST_SENT -> OutlinedButton(onClick = {}, enabled = false) {
                    Text(stringResource(R.string.friends_request_sent))
                }
                // Enviarle una solicitud a quien ya me envió una la acepta.
                PlayerRelation.REQUEST_RECEIVED -> Button(onClick = { actions.onSendRequest(player.id) }, enabled = !busy) {
                    Text(stringResource(R.string.action_accept))
                }
                PlayerRelation.FRIEND -> Text(
                    stringResource(R.string.friends_already_friends),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun FriendsList(uiState: FriendsUiState, actions: FriendsActions, onSearch: () -> Unit) {
    if (uiState.friends.isEmpty()) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { EmptyState(stringResource(R.string.friends_empty), iconRes = R.drawable.ic_group) }
            item {
                Button(onClick = onSearch, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.friends_search_players))
                }
            }
        }
        return
    }
    var toRemove by remember { mutableStateOf<PlayerSummary?>(null) }
    PlayerLazyList(uiState.friends, actions.onOpenPlayer) { friend ->
        IconButton(onClick = { actions.onMessageFriend(friend.id) }) {
            Icon(painterResource(R.drawable.ic_chat), stringResource(R.string.friends_message), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = { toRemove = friend }, enabled = friend.id !in uiState.busyIds) {
            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.friends_remove))
        }
    }
    toRemove?.let { friend ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text(stringResource(R.string.friends_remove_title, friend.nickname)) },
            text = { Text(stringResource(R.string.friends_remove_text)) },
            confirmButton = {
                TextButton(onClick = {
                    actions.onRemoveFriend(friend.id)
                    toRemove = null
                }) { Text(stringResource(R.string.friends_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { toRemove = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun RequestsList(uiState: FriendsUiState, actions: FriendsActions) {
    val colors = MaterialTheme.colorScheme
    val count = uiState.incomingRequests.size
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            // El resumen se actualiza con las solicitudes reales del usuario.
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(colors.primaryContainer.copy(alpha = .65f)),
            ) {
                Canvas(Modifier.matchParentSize()) {
                    val ink = colors.onPrimaryContainer.copy(alpha = .10f)
                    val radius = size.height * .58f
                    val center = Offset(size.width - radius * .42f, size.height * .92f)
                    drawCircle(ink, radius, center, style = Stroke(2.dp.toPx()))
                    drawCircle(ink, radius * .35f, center, style = Stroke(2.dp.toPx()))
                    for (i in 0 until 5) {
                        val angle = i * 2.0 * Math.PI / 5.0
                        val dx = kotlin.math.cos(angle).toFloat()
                        val dy = kotlin.math.sin(angle).toFloat()
                        drawLine(ink, Offset(center.x + dx * radius * .35f, center.y + dy * radius * .35f),
                            Offset(center.x + dx * radius, center.y + dy * radius), 2.dp.toPx())
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_person_add), null,
                            Modifier.size(24.dp), tint = colors.onPrimaryContainer)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            if (count == 0) {
                                stringResource(R.string.friends_requests_none)
                            } else {
                                pluralStringResource(R.plurals.friends_requests_pending, count, count)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.onPrimaryContainer,
                        )
                        Text(
                            stringResource(
                                if (count == 0) R.string.friends_requests_hint_empty else R.string.friends_requests_hint,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onPrimaryContainer,
                        )
                    }
                }
            }
        }
        if (count == 0) {
            item { EmptyState(stringResource(R.string.friends_requests_empty), iconRes = R.drawable.ic_group) }
        }
        items(uiState.incomingRequests, key = { it.requestId }) { request ->
            val player = request.player
            val busy = request.requestId in uiState.busyIds
            FulbazoCard(Modifier.fillMaxWidth().animateItem()) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(photoUri = player.photoUri, contentDescription = null,
                            size = 60.dp, name = player.fullName)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(player.nickname, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(player.fullName, style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val district = player.district.orEmpty()
                            if (district.isNotBlank()) {
                                Text(district,
                                    modifier = Modifier.clip(RoundedCornerShape(50))
                                        .background(colors.surfaceVariant)
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    // Las tres acciones conservan los callbacks originales del ViewModel.
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { actions.onRespond(request.requestId, true) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        ) {
                            Text(stringResource(R.string.action_accept),
                                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        }
                        OutlinedButton(
                            onClick = { actions.onOpenPlayer(player.id) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        ) {
                            Text(stringResource(R.string.friends_view_profile), style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center)
                        }
                        TextButton(
                            onClick = { actions.onRespond(request.requestId, false) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        ) {
                            Text(stringResource(R.string.action_decline),
                                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        }
                    }
                    if (busy) {
                        Text(stringResource(R.string.friends_request_processing), modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupsList(uiState: FriendsUiState, actions: FriendsActions) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Button(onClick = { actions.onOpenGroup(null) }, modifier = Modifier.fillMaxWidth()) {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.friends_new_group))
            }
        }
        if (uiState.groups.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EmptyState(stringResource(R.string.friends_groups_empty), iconRes = R.drawable.ic_group)
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.primaryContainer)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_group), null,
                            modifier = Modifier.size(28.dp), tint = colors.onPrimaryContainer)
                        Text(
                            stringResource(R.string.friends_groups_hint),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onPrimaryContainer,
                        )
                    }
                }
            }
        }
        items(uiState.groups, key = { it.id }) { group ->
            FulbazoCard(
                Modifier.fillMaxWidth().animateItem()
                    .clickable(role = Role.Button, onClick = { actions.onOpenGroup(group.id) }),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_group), null,
                            modifier = Modifier.size(26.dp), tint = colors.onPrimaryContainer)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(group.name, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(R.string.friends_group_members,
                                group.memberNicknames.size, group.memberNicknames.joinToString(", ")),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(stringResource(R.string.friends_edit_group), style = MaterialTheme.typography.labelMedium,
                            color = colors.primary, fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalIconButton(onClick = { actions.onOpenGroupChat(group.id) }) {
                        Icon(painterResource(R.drawable.ic_chat), stringResource(R.string.friends_group_chat))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerLazyList(
    players: List<PlayerSummary>,
    onOpenPlayer: (String) -> Unit,
    action: @Composable (PlayerSummary) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(players, key = { it.id }) { player ->
            FulbazoCard(Modifier.fillMaxWidth().animateItem()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).clickable(
                            onClickLabel = stringResource(R.string.friends_view_profile_of, player.nickname),
                            role = Role.Button,
                            onClick = { onOpenPlayer(player.id) },
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayerRow(player, subtitle = stringResource(R.string.friends_player_subtitle, player.fullName, player.district),
                            modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(6.dp))
                        val profileColor = MaterialTheme.colorScheme.primary
                        Box(
                            modifier = Modifier.size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Icono de perfil dibujado sin recursos ni dependencias adicionales.
                            Canvas(Modifier.size(21.dp)) {
                                drawCircle(profileColor, radius = size.width * .18f,
                                    center = Offset(size.width * .5f, size.height * .27f))
                                drawArc(profileColor, startAngle = 180f, sweepAngle = 180f,
                                    useCenter = true,
                                    topLeft = Offset(size.width * .08f, size.height * .48f),
                                    size = Size(size.width * .84f, size.height * .78f))
                            }
                        }
                    }
                    action(player)
                }
            }
        }
    }
}

@Composable
private fun PlayerRow(player: PlayerSummary, subtitle: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(photoUri = player.photoUri, contentDescription = null, size = 44.dp, name = player.fullName)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(player.nickname, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
