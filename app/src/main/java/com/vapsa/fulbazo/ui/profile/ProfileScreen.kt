package com.vapsa.fulbazo.ui.profile

import android.widget.Toast
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.CommunityStats
import com.vapsa.fulbazo.domain.model.SelfAssessment
import com.vapsa.fulbazo.domain.model.User
import com.vapsa.fulbazo.ui.components.FulbazoCard
import com.vapsa.fulbazo.ui.components.IconTag
import com.vapsa.fulbazo.ui.components.ProfileHeader
import com.vapsa.fulbazo.ui.components.PlayerScorePanel
import com.vapsa.fulbazo.ui.stats.labelRes
import com.vapsa.fulbazo.ui.reviews.PlayerReviewsSection
import com.vapsa.fulbazo.ui.theme.FulbazoTheme
import com.vapsa.fulbazo.ui.theme.Spacing
import java.time.LocalDate
import com.vapsa.fulbazo.ui.components.SkeletonLayout
import com.vapsa.fulbazo.ui.components.LoadingState

@Composable
fun ProfileRoute(
    onEditStats: () -> Unit,
    onEditProfile: () -> Unit,
    onLoggedOut: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val loggedOut by viewModel.loggedOut.collectAsStateWithLifecycle()

    val accountDeleted by viewModel.accountDeleted.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val deletionError by viewModel.deletionError.collectAsStateWithLifecycle()
    var confirmDeletion by remember { mutableStateOf(false) }

    LaunchedEffect(loggedOut, accountDeleted) {
        if (!loggedOut) return@LaunchedEffect
        if (accountDeleted) {
            Toast.makeText(context, R.string.account_deleted, Toast.LENGTH_LONG).show()
        }
        onLoggedOut()
    }

    ProfileScreen(
        uiState = uiState,
        onEditStats = onEditStats,
        onEditProfile = onEditProfile,
        onLogout = viewModel::logout,
        onDeleteAccount = { confirmDeletion = true },
        modifier = modifier,
        reviewsSection = uiState.user?.id?.let { userId ->
            { PlayerReviewsSection(userId, isOwnProfile = true) }
        },
    )
    if (confirmDeletion && !loggedOut) {
        var password by remember { mutableStateOf("") }
        val dismiss = {
            confirmDeletion = false
            viewModel.clearDeletionError()
        }
        AlertDialog(
            onDismissRequest = { if (!deleting) dismiss() },
            title = { Text(stringResource(R.string.account_delete)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.account_delete_warning))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.auth_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        enabled = !deleting,
                    )
                    if (deleting) CircularProgressIndicator()
                    deletionError?.let {
                        val message = when (it) {
                            com.vapsa.fulbazo.domain.repository.AccountDeletionResult.INVALID_PASSWORD -> R.string.account_delete_password
                            com.vapsa.fulbazo.domain.repository.AccountDeletionResult.NETWORK -> R.string.account_network_error
                            else -> R.string.generic_error
                        }
                        Text(stringResource(message), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = password.isNotBlank() && !deleting,
                    onClick = { viewModel.requestDeletion(password); password = "" },
                ) { Text(stringResource(R.string.account_delete_request)) }
            },
            dismissButton = {
                TextButton(onClick = dismiss, enabled = !deleting) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    onEditStats: () -> Unit,
    modifier: Modifier = Modifier,
    onEditProfile: () -> Unit = {},
    onLogout: () -> Unit = {},
    onDeleteAccount: (() -> Unit)? = null,
    /** Comentarios recibidos y resumen de IA (fuera de las vistas previas). */
    reviewsSection: (@Composable () -> Unit)? = null,
) {
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    val user = uiState.user
    if (uiState.isLoading || user == null) {
        LoadingState(modifier.fillMaxSize(), SkeletonLayout.PROFILE)
        return
    }
    val self = uiState.stats?.selfAssessment
    val community = uiState.stats?.community ?: CommunityStats()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Portada verde con el avatar; el apodo es el nombre principal del jugador.
        ProfileHeader(
            nickname = user.nickname,
            subtitle = "${user.fullName} · ${user.district}",
            photoUri = user.photoUri,
            name = user.fullName,
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
        SelfStatsCard(self)
        CommunityStatsCard(community)
        reviewsSection?.let { section ->
            FulbazoCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) { section() }
            }
        }

        Button(onClick = onEditStats, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(
                    if (self == null) R.string.profile_complete_stats else R.string.profile_edit_stats,
                ),
            )
        }
        OutlinedButton(onClick = onEditProfile, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.profile_edit))
        }
        TextButton(
            onClick = { confirmLogout = true },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Text(stringResource(R.string.profile_logout))
        }
        if (onDeleteAccount != null) {
            TextButton(
                onClick = onDeleteAccount,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.account_delete)) }
        }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(R.string.profile_logout_title)) },
            text = { Text(stringResource(R.string.profile_logout_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) { Text(stringResource(R.string.profile_logout)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelfStatsCard(self: SelfAssessment?) {
    StatsCard(title = stringResource(R.string.profile_how_i_see_me)) {
        if (self == null) {
            Text(
                stringResource(R.string.profile_no_self_stats),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@StatsCard
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            IconTag(R.drawable.ic_sports_soccer, stringResource(self.mainPosition.labelRes))
            IconTag(
                R.drawable.ic_directions_run,
                stringResource(R.string.player_foot, stringResource(self.dominantFoot.labelRes).lowercase()),
            )
        }
        PlayerScorePanel(stringResource(R.string.stats_overall_field), self.fieldOverall)
        self.goalkeeperOverall?.let { PlayerScorePanel(stringResource(R.string.stats_overall_goalkeeper), it) }
    }
}

@Composable
private fun CommunityStatsCard(community: CommunityStats) {
    StatsCard(title = stringResource(R.string.profile_how_they_see_me)) {
        val field = community.asFieldPlayer
        val goalkeeper = community.asGoalkeeper
        if (field == null && goalkeeper == null) {
            Text(
                stringResource(R.string.profile_no_community_stats),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@StatsCard
        }
        field?.let {
            PlayerScorePanel(
                label = stringResource(R.string.stats_overall_field),
                value = it.overall,
                detail = stringResource(R.string.profile_votes, it.votes),
            )
        }
        goalkeeper?.let {
            PlayerScorePanel(
                label = stringResource(R.string.stats_overall_goalkeeper),
                value = it.overall,
                detail = stringResource(R.string.profile_votes, it.votes),
            )
        }
    }
}

@Composable
private fun StatsCard(title: String, content: @Composable () -> Unit) {
    FulbazoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            content()
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    FulbazoTheme {
        ProfileScreen(
            uiState = ProfileUiState(
                isLoading = false,
                user = User(
                    id = "1",
                    firstName = "Lucía",
                    lastName = "Quispe",
                    nickname = "lu.quispe",
                    phone = "912345678",
                    email = "lucia@fulbazo.com",
                    birthDate = LocalDate.of(2004, 5, 20),
                    district = "Cayma",
                ),
            ),
            onEditStats = {},
        )
    }
}
