package com.vapsa.fulbazo.ui.match.mine

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.JoinRequestStatus
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.ui.components.EmptyState
import com.vapsa.fulbazo.ui.components.ErrorState
import com.vapsa.fulbazo.ui.components.LoadingState
import com.vapsa.fulbazo.ui.match.MatchCard
import com.vapsa.fulbazo.ui.match.MatchItem
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource

@Composable
fun MyMatchesRoute(
    onOpenMatch: (matchId: String) -> Unit,
    onCreateMatch: () -> Unit,
    onExploreMap: () -> Unit,
    onRateMatch: (matchId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MyMatchesViewModel = hiltViewModel(),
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
        MyMatchesScreen(
            uiState = uiState,
            actions = MyMatchesActions(
                onOpenMatch = onOpenMatch,
                onCreateMatch = onCreateMatch,
                onExploreMap = onExploreMap,
                onRateMatch = onRateMatch,
                onCancelRequest = viewModel::cancelRequest,
                onRetry = viewModel::retry,
            ),
        )
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

data class MyMatchesActions(
    val onOpenMatch: (String) -> Unit = {},
    val onCreateMatch: () -> Unit = {},
    val onExploreMap: () -> Unit = {},
    val onRateMatch: (String) -> Unit = {},
    val onCancelRequest: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
fun MyMatchesScreen(
    uiState: MyMatchesUiState,
    actions: MyMatchesActions,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Column(modifier.fillMaxSize()) {
        // Se mantienen los textos y las acciones de las pestañas originales.
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = {
                Text(stringResource(R.string.my_matches_tab_upcoming, uiState.upcoming.size))
            })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = {
                Text(stringResource(R.string.my_matches_tab_requests, uiState.pendingRequestsCount))
            })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = {
                Text(stringResource(R.string.my_matches_tab_history, uiState.history.size))
            })
        }
        when {
            uiState.isLoading -> LoadingState(Modifier.fillMaxWidth())
            uiState.loadFailed -> ErrorState(
                stringResource(R.string.my_matches_load_error),
                onRetry = actions.onRetry,
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "activity_summary") {
                    ActivitySummary(uiState)
                }
                when (selectedTab) {
                    0 -> {
                        item(key = "weekly_activity") { WeeklyActivity(uiState.history) }
                        upcomingTab(uiState, actions)
                        item(key = "match_actions") { MatchActions(actions) }
                    }
                    1 -> requestsTab(uiState, actions)
                    else -> historyTab(uiState, actions)
                }
            }
        }
    }
}

// El fondo de cancha se dibuja con Compose, sin recursos ni dependencias nuevos.
@Composable
private fun ActivitySummary(state: MyMatchesUiState) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    val lineColor = colors.onPrimary.copy(alpha = 0.17f)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = colors.primary, contentColor = colors.onPrimary),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Canvas(
                Modifier.matchParentSize().background(
                    Brush.horizontalGradient(listOf(colors.primary, colors.primary.copy(alpha = 0.84f)))
                )
            ) {
                val w = size.width
                val h = size.height
                val stroke = Stroke(width = 1.5.dp.toPx())
                val left = w * 0.45f
                val top = h * 0.06f
                val pitchW = w * 0.53f
                val pitchH = h * 0.88f
                drawRect(lineColor, Offset(left, top), Size(pitchW, pitchH), style = stroke)
                drawLine(lineColor, Offset(left + pitchW / 2, top), Offset(left + pitchW / 2, top + pitchH), stroke.width)
                drawCircle(lineColor, radius = pitchH * 0.19f, center = Offset(left + pitchW / 2, h / 2), style = stroke)
                drawRect(lineColor, Offset(left, h * 0.28f), Size(pitchW * 0.17f, h * 0.44f), style = stroke)
                drawRect(lineColor, Offset(left + pitchW * 0.83f, h * 0.28f), Size(pitchW * 0.17f, h * 0.44f), style = stroke)
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.my_matches_banner_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.my_matches_banner_subtitle), style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(stringResource(R.string.my_matches_stat_upcoming), state.upcoming.size, MatchGlyph.CALENDAR, Modifier.weight(1f))
                    StatTile(stringResource(R.string.my_matches_stat_requests), state.pendingRequestsCount, MatchGlyph.PEOPLE, Modifier.weight(1f))
                    StatTile(stringResource(R.string.my_matches_stat_history), state.history.size, MatchGlyph.HISTORY, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, count: Int, glyph: MatchGlyph, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.background(colors.surface, RoundedCornerShape(13.dp)).padding(horizontal = 3.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            SportGlyph(glyph, colors.primary, Modifier.size(19.dp))
            Text(count.toString(), style = MaterialTheme.typography.titleLarge, color = colors.primary, fontWeight = FontWeight.Bold)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurface, textAlign = TextAlign.Center)
    }
}

// Cuenta únicamente los partidos del historial no cancelados de la semana actual.
@Composable
private fun WeeklyActivity(history: List<MatchItem>) {
    val today = LocalDate.now()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val counts = remember(history, monday, today) {
        List(7) { index ->
            val date = monday.plusDays(index.toLong())
            history.count { it.status != MatchStatus.CANCELLED && it.dateTime.toLocalDate() == date && !date.isAfter(today) }
        }
    }
    val maximum = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    val days = stringArrayResource(R.array.my_matches_weekdays)
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SportGlyph(MatchGlyph.CHART, colors.primary, Modifier.size(20.dp))
                Text(stringResource(R.string.my_matches_weekly_title), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(pluralStringResource(R.plurals.my_matches_weekly_count, counts.sum(), counts.sum()), style = MaterialTheme.typography.labelMedium, color = colors.primary)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                counts.forEachIndexed { index, count ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Box(Modifier.fillMaxWidth().height(30.dp), contentAlignment = Alignment.BottomCenter) {
                            val barHeight = if (count == 0) 3.dp else (30f * count / maximum).coerceAtLeast(5f).dp
                            Box(Modifier.fillMaxWidth(0.62f).height(barHeight).background(
                                if (count == 0) colors.outlineVariant else colors.primary,
                                RoundedCornerShape(4.dp)
                            ))
                        }
                        Text(days[index], style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            Text(stringResource(R.string.my_matches_weekly_hint), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun MatchActions(actions: MyMatchesActions) {
    // Dos acciones disponibles incluso si el usuario ya tiene próximos partidos.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = actions.onExploreMap, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SportGlyph(MatchGlyph.PIN, MaterialTheme.colorScheme.primary, Modifier.size(17.dp))
                Text(stringResource(R.string.my_matches_explore_map), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
        }
        Button(onClick = actions.onCreateMatch, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SportGlyph(MatchGlyph.PLUS, androidx.compose.material3.LocalContentColor.current, Modifier.size(17.dp))
                Text(stringResource(R.string.map_create_match), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

private fun LazyListScope.upcomingTab(uiState: MyMatchesUiState, actions: MyMatchesActions) {
    if (uiState.upcoming.isEmpty()) {
        item(key = "upcoming_empty") {
            // Se conserva el recurso original de la portería.
            EmptyState(stringResource(R.string.my_matches_upcoming_empty), iconRes = R.drawable.ic_matches)
        }
        return
    }
    item(key = "upcoming_title") {
        Text(stringResource(R.string.my_matches_upcoming_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    // Se conserva MatchCard para aprovechar las mejoras integradas de Patrick y Alim.
    items(uiState.upcoming, key = { it.matchId }) { match ->
        MatchCard(match, onClick = { actions.onOpenMatch(match.matchId) }, modifier = Modifier.animateItem())
    }
}

private fun LazyListScope.requestsTab(uiState: MyMatchesUiState, actions: MyMatchesActions) {
    if (uiState.requests.isEmpty()) {
        item { EmptyState(stringResource(R.string.my_matches_requests_empty)) }
        return
    }
    items(uiState.requests, key = { it.requestId }) { request ->
        val match = request.match ?: return@items
        MatchCard(match, onClick = { actions.onOpenMatch(match.matchId) }, modifier = Modifier.animateItem()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(request.status.labelRes), style = MaterialTheme.typography.labelLarge)
                if (request.status == JoinRequestStatus.PENDING) {
                    OutlinedButton(
                        onClick = { actions.onCancelRequest(request.requestId) },
                        enabled = request.requestId !in uiState.busyRequestIds,
                    ) { Text(stringResource(R.string.match_detail_cancel_request)) }
                }
            }
        }
    }
}

private fun LazyListScope.historyTab(uiState: MyMatchesUiState, actions: MyMatchesActions) {
    if (uiState.history.isEmpty()) {
        item { EmptyState(stringResource(R.string.my_matches_history_empty)) }
        return
    }
    items(uiState.history, key = { it.matchId }) { match ->
        MatchCard(match, onClick = { actions.onOpenMatch(match.matchId) }) {
            if (match.status != com.vapsa.fulbazo.domain.model.MatchStatus.CANCELLED) OutlinedButton(
                onClick = { actions.onRateMatch(match.matchId) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.rate_open))
            }
        }
    }
}

private val JoinRequestStatus.labelRes: Int
    get() = when (this) {
        JoinRequestStatus.PENDING -> R.string.my_matches_status_pending
        JoinRequestStatus.ACCEPTED -> R.string.my_matches_status_accepted
        JoinRequestStatus.CANCELLED -> R.string.match_card_cancelled
        JoinRequestStatus.REJECTED -> R.string.my_matches_status_rejected
    }

private enum class MatchGlyph { CALENDAR, PEOPLE, HISTORY, CHART, PIN, PLUS }

// Iconos vectoriales decorativos; las etiquetas de texto aportan la accesibilidad.
@Composable
private fun SportGlyph(glyph: MatchGlyph, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.085f
        fun point(x: Float, y: Float) = Offset(w * x, h * y)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, point(x1, y1), point(x2, y2), stroke, StrokeCap.Round)
        }
        fun circle(x: Float, y: Float, r: Float) {
            drawCircle(color, w * r, point(x, y), style = Stroke(stroke))
        }
        when (glyph) {
            MatchGlyph.CALENDAR -> {
                drawRect(color, point(.13f, .21f), Size(w * .74f, h * .65f), style = Stroke(stroke))
                line(.13f, .42f, .87f, .42f)
                line(.32f, .12f, .32f, .31f)
                line(.68f, .12f, .68f, .31f)
                line(.35f, .63f, .48f, .63f)
            }
            MatchGlyph.PEOPLE -> {
                circle(.36f, .31f, .16f)
                circle(.73f, .35f, .12f)
                drawArc(color, 180f, 180f, false, point(.08f, .53f), Size(w * .56f, h * .5f), style = Stroke(stroke, cap = StrokeCap.Round))
                drawArc(color, 205f, 155f, false, point(.57f, .55f), Size(w * .39f, h * .42f), style = Stroke(stroke, cap = StrokeCap.Round))
            }
            MatchGlyph.HISTORY -> {
                circle(.5f, .5f, .36f)
                line(.5f, .28f, .5f, .5f)
                line(.5f, .5f, .67f, .61f)
            }
            MatchGlyph.CHART -> {
                line(.15f, .85f, .86f, .85f)
                line(.27f, .7f, .27f, .48f)
                line(.5f, .7f, .5f, .22f)
                line(.73f, .7f, .73f, .35f)
            }
            MatchGlyph.PIN -> {
                val pin = Path().apply {
                    moveTo(w * .5f, h * .91f)
                    cubicTo(w * .4f, h * .76f, w * .17f, h * .57f, w * .17f, h * .4f)
                    cubicTo(w * .17f, h * .02f, w * .83f, h * .02f, w * .83f, h * .4f)
                    cubicTo(w * .83f, h * .57f, w * .6f, h * .76f, w * .5f, h * .91f)
                    close()
                }
                drawPath(pin, color, style = Stroke(stroke))
                circle(.5f, .38f, .12f)
            }
            MatchGlyph.PLUS -> {
                line(.5f, .2f, .5f, .8f)
                line(.2f, .5f, .8f, .5f)
            }
        }
    }
}
