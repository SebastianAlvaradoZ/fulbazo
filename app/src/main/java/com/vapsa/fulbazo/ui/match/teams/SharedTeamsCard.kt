package com.vapsa.fulbazo.ui.match.teams

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.TeamMember
import com.vapsa.fulbazo.domain.model.TeamSide
import com.vapsa.fulbazo.ui.components.FulbazoCard

const val SHARED_TEAMS_TAG = "shared_teams"

/** Tarjeta "Equipos del partido" para el anfitrión y los jugadores, si ya se compartieron. */
@Composable
fun SharedTeamsSection(
    matchId: String,
    modifier: Modifier = Modifier,
    viewModel: SharedTeamsViewModel = hiltViewModel<SharedTeamsViewModel, SharedTeamsViewModel.Factory>(
        key = "shared-teams-$matchId",
    ) { factory -> factory.create(matchId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SharedTeamsCard(uiState, modifier)
}

@Composable
fun SharedTeamsCard(state: SharedTeamsUiState, modifier: Modifier = Modifier) {
    val teams = state.teams
    AnimatedVisibility(
        visible = teams != null,
        modifier = modifier,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        if (teams == null) return@AnimatedVisibility
        FulbazoCard(modifier = Modifier.fillMaxWidth().testTag(SHARED_TEAMS_TAG)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_group), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.shared_teams_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(if (teams.generatedByAi) R.string.teams_ai_label else R.string.teams_local_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val side = state.mySide
                if (side != null) {
                    val letter = stringResource(if (side == TeamSide.A) R.string.shared_teams_side_a else R.string.shared_teams_side_b)
                    Text(
                        stringResource(R.string.shared_teams_your_team, letter),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                } else if (state.currentUserId != null) {
                    Text(
                        stringResource(R.string.shared_teams_not_in),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SharedTeamColumn(stringResource(R.string.teams_a), teams.teamA, state.currentUserId, side == TeamSide.A, Modifier.weight(1f))
                    SharedTeamColumn(stringResource(R.string.teams_b), teams.teamB, state.currentUserId, side == TeamSide.B, Modifier.weight(1f))
                }
                if (teams.explanation.isNotBlank()) {
                    Text(teams.explanation, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Columna de un equipo; la del usuario se resalta en verde y su nombre dice "(tú)". */
@Composable
private fun SharedTeamColumn(
    title: String,
    members: List<TeamMember>,
    currentUserId: String?,
    isMine: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isMine) colors.primaryContainer else colors.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "$title (${members.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (isMine) colors.onPrimaryContainer else colors.onSurface,
        )
        members.forEach { member ->
            val base = if (member.isGoalkeeper) stringResource(R.string.teams_goalkeeper_member, member.nickname) else member.nickname
            val me = member.id == currentUserId
            Text(
                if (me) stringResource(R.string.shared_teams_you, base) else base,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (me) FontWeight.Bold else null,
                color = when {
                    me -> colors.primary
                    isMine -> colors.onPrimaryContainer
                    else -> colors.onSurface
                },
            )
        }
    }
}
