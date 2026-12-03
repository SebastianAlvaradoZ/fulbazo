package com.vapsa.fulbazo.ui.match.create

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.NewMatch
import com.vapsa.fulbazo.ui.components.DateField
import com.vapsa.fulbazo.ui.components.LoadingState
import com.vapsa.fulbazo.ui.components.TimeField
import com.vapsa.fulbazo.ui.match.labelRes
import java.time.LocalDate
import java.time.LocalTime
import androidx.compose.ui.res.pluralStringResource
import com.vapsa.fulbazo.ui.theme.brandGradient
import com.vapsa.fulbazo.ui.components.SkeletonLayout
import com.vapsa.fulbazo.BuildConfig
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Hasta cuántos días adelante se puede programar un partido. */
private const val MAX_DAYS_AHEAD = 60L

@Composable
fun CreateMatchRoute(
    onNavigateBack: () -> Unit,
    onCreated: () -> Unit,
    initialCourtId: String? = null,
    viewModel: CreateMatchViewModel = hiltViewModel<CreateMatchViewModel, CreateMatchViewModel.Factory>(
        key = "create-match-$initialCourtId",
    ) { factory -> factory.create(initialCourtId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = stringResource(R.string.create_match_failed)
    LaunchedEffect(uiState.createdMatchId) {
        if (uiState.createdMatchId != null) {
            viewModel.onResultHandled()
            onCreated()
        }
    }
    LaunchedEffect(uiState.saveFailed, errorMessage) {
        if (uiState.saveFailed) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.onResultHandled()
        }
    }

    CreateMatchScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        actions = CreateMatchActions(
            onBack = onNavigateBack,
            onCourtSelected = viewModel::onCourtSelected,
            onCourtQueryChange = viewModel::onCourtQueryChange,
            onCourtDistrictChange = viewModel::onCourtDistrictChange,
            onDateChange = viewModel::onDateChange,
            onTimeChange = viewModel::onTimeChange,
            onSlotsChange = viewModel::onSlotsChange,
            onLevelChange = viewModel::onLevelChange,
            onDescriptionChange = viewModel::onDescriptionChange,
            onToggleFriend = viewModel::onToggleFriend,
            onToggleGroup = viewModel::onToggleGroup,
            onCreate = viewModel::createMatch,
        ),
    )
}

data class CreateMatchActions(
    val onBack: () -> Unit = {},
    val onCourtSelected: (courtId: String) -> Unit = {},
    val onCourtQueryChange: (String) -> Unit = {},
    val onCourtDistrictChange: (String?) -> Unit = {},
    val onDateChange: (LocalDate) -> Unit = {},
    val onTimeChange: (LocalTime) -> Unit = {},
    val onSlotsChange: (Int) -> Unit = {},
    val onLevelChange: (MatchLevel) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onToggleFriend: (String) -> Unit = {},
    val onToggleGroup: (String) -> Unit = {},
    val onCreate: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateMatchScreen(
    uiState: CreateMatchUiState,
    actions: CreateMatchActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /** Sin clave de Google Maps el selector muestra solo la búsqueda y la lista. */
    mapsAvailable: Boolean = BuildConfig.HAS_MAPS_API_KEY,
) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    if (pickerOpen) {
        CourtPickerDialog(
            uiState = uiState,
            mapsAvailable = mapsAvailable,
            onQueryChange = actions.onCourtQueryChange,
            onDistrictChange = actions.onCourtDistrictChange,
            onCourtChosen = {
                actions.onCourtSelected(it)
                actions.onCourtQueryChange("") // La próxima vez se abre sin búsqueda.
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false },
        )
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.create_match_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        if (uiState.isLoading) {
            LoadingState(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                SkeletonLayout.FORM,
            )
            return@Scaffold
        }
        val enabled = !uiState.isSaving
        val errors = uiState.errors
        val today = LocalDate.now()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CreateMatchBanner()

            MatchFormSection("01", stringResource(R.string.create_match_section_place)) {
                CourtPickerField(
                    selected = uiState.selectedCourt,
                    onClick = { pickerOpen = true },
                    label = stringResource(R.string.create_match_court),
                    error = if (CreateMatchError.COURT_REQUIRED in errors) {
                        stringResource(R.string.create_match_error_court)
                    } else {
                        null
                    },
                    enabled = enabled,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DateField(
                        value = uiState.date,
                        onValueChange = actions.onDateChange,
                        label = stringResource(R.string.create_match_date),
                        error = when {
                            CreateMatchError.DATE_REQUIRED in errors -> stringResource(R.string.create_match_error_date)
                            CreateMatchError.DATE_IN_PAST in errors -> stringResource(R.string.create_match_error_past)
                            else -> null
                        },
                        enabled = enabled,
                        minDate = today,
                        maxDate = today.plusDays(MAX_DAYS_AHEAD),
                        initialDisplayedDate = today,
                        modifier = Modifier.weight(1f),
                    )
                    TimeField(
                        value = uiState.time,
                        onValueChange = actions.onTimeChange,
                        label = stringResource(R.string.create_match_time),
                        error = if (CreateMatchError.TIME_REQUIRED in errors) {
                            stringResource(R.string.create_match_error_time)
                        } else {
                            null
                        },
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                    )
                }
                // La losa ya tiene un partido que se cruza con este horario.
                uiState.courtConflict?.let { conflict ->
                    Text(
                        text = courtBusyMessage(conflict),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            MatchFormSection("02", stringResource(R.string.create_match_section_team)) {
                SectionTitle(stringResource(R.string.create_match_slots))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    FilledTonalIconButton(
                        onClick = { actions.onSlotsChange(uiState.slots - 1) },
                        enabled = enabled && uiState.canDecreaseSlots,
                    ) {
                        Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.create_match_slots_less))
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = uiState.slots.toString(),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(stringResource(R.string.create_match_total_players), style = MaterialTheme.typography.labelMedium)
                    }
                    FilledTonalIconButton(
                        onClick = { actions.onSlotsChange(uiState.slots + 1) },
                        enabled = enabled && uiState.canIncreaseSlots,
                    ) {
                        Icon(painterResource(R.drawable.ic_add), stringResource(R.string.create_match_slots_more))
                    }
                }

                SlotsPreview(uiState.slots)
                HorizontalDivider()
                SectionTitle(stringResource(R.string.create_match_level))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MatchLevel.entries.forEach { level ->
                        FilterChip(
                            selected = uiState.level == level,
                            onClick = { actions.onLevelChange(level) },
                            label = { Text(stringResource(level.labelRes)) },
                            enabled = enabled,
                        )
                    }
                }
            }

            MatchFormSection("03", stringResource(R.string.create_match_section_details)) {
                OutlinedTextField(
                    value = uiState.description,
                    onValueChange = actions.onDescriptionChange,
                    label = { Text(stringResource(R.string.create_match_description)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    shape = RoundedCornerShape(14.dp),
                    minLines = 2,
                    maxLines = 4,
                    isError = CreateMatchError.DESCRIPTION_TOO_LONG in errors,
                    supportingText = {
                        Text(
                            stringResource(
                                R.string.create_match_description_counter,
                                uiState.description.trim().length,
                                NewMatch.MAX_DESCRIPTION_LENGTH,
                            ),
                        )
                    },
                )
            }

            MatchFormSection("04", stringResource(R.string.create_match_section_invite)) {
                InviteSection(uiState = uiState, actions = actions, enabled = enabled)
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = actions.onCreate,
                enabled = enabled && uiState.courtConflict == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.create_match_button), fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InviteSection(uiState: CreateMatchUiState, actions: CreateMatchActions, enabled: Boolean) {
    if (uiState.friends.isEmpty()) {
        Text(
            stringResource(R.string.create_match_no_friends),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    if (uiState.groups.isNotEmpty()) {
        Text(stringResource(R.string.create_match_invite_groups), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.groups.forEach { group ->
                FilterChip(
                    selected = group.id in uiState.invitedGroupIds,
                    onClick = { actions.onToggleGroup(group.id) },
                    label = { Text(stringResource(R.string.create_match_group_chip, group.name, group.memberIds.size)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_group), null, Modifier.size(18.dp)) },
                    enabled = enabled,
                )
            }
        }
    }
    Text(stringResource(R.string.create_match_invite_friends), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        uiState.friends.forEach { friend ->
            FilterChip(
                // Un amigo cuenta como elegido si viene en un grupo seleccionado.
                selected = friend.id in uiState.inviteeIds,
                onClick = { actions.onToggleFriend(friend.id) },
                label = { Text(friend.nickname) },
                enabled = enabled,
            )
        }
    }
    val count = uiState.inviteeIds.size
    if (count > 0) {
        Text(
            stringResource(R.string.create_match_invitees, count),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

/** Encabezado deportivo; la cancha se dibuja sin imágenes externas. */
@Composable
private fun CreateMatchBanner() {
    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(brandGradient()),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val ink = Color.White.copy(alpha = 0.17f)
            val x = size.width * 0.72f
            val y = size.height * 0.12f
            val w = size.width * 0.26f
            val h = size.height * 0.76f
            val stroke = 1.5.dp.toPx()
            drawRect(ink, Offset(x, y), Size(w, h), style = Stroke(stroke))
            drawLine(ink, Offset(x, y + h / 2), Offset(x + w, y + h / 2), stroke)
            drawCircle(ink, radius = minOf(w, h) * 0.20f,
                center = Offset(x + w / 2, y + h / 2), style = Stroke(stroke))
            drawRect(ink, Offset(x + w * 0.25f, y), Size(w * 0.5f, h * 0.22f), style = Stroke(stroke))
            drawRect(ink, Offset(x + w * 0.25f, y + h * 0.78f), Size(w * 0.5f, h * 0.22f), style = Stroke(stroke))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.create_match_banner_title), style = MaterialTheme.typography.titleLarge,
                color = Color.White, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.create_match_banner_subtitle),
                style = MaterialTheme.typography.bodySmall, color = Color.White)
            Text(stringResource(R.string.create_match_host_note),
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

/** Contenedor visual para agrupar los campos sin cambiar su comportamiento. */
@Composable
private fun MatchFormSection(
    number: String,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp))
                    .background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                    Text(number, color = colors.onPrimaryContainer,
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

/** Representación de la capacidad, no de jugadores inscritos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlotsPreview(slots: Int) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(colors.primaryContainer.copy(alpha = 0.45f)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(slots) { index ->
                Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (index == 0) colors.primary else colors.surface),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_group), contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = if (index == 0) colors.onPrimary else colors.primary)
                }
            }
        }
        Text(pluralStringResource(R.plurals.create_match_slots_summary, slots - 1, slots - 1),
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}
