package com.vapsa.fulbazo.ui.match.teams

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAiRepository
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeMatchRepository
import com.vapsa.fulbazo.data.repository.FakePlayerRepository
import com.vapsa.fulbazo.data.repository.FakeStatsRepository
import com.vapsa.fulbazo.data.repository.FakeTeamsRepository
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TeamBuilderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val authRepository = FakeAuthRepository(latencyMillis = 0)
    private val aiRepository = FakeAiRepository(latencyMillis = 0)
    private val teamsRepository = FakeTeamsRepository(latencyMillis = 0)

    /** Partido de prueba con carlos, maria y pedro. */
    private fun viewModel() = TeamBuilderViewModel(
        matchId = FakeMatchRepository.SEED_MATCH_ID,
        matchRepository = FakeMatchRepository(latencyMillis = 0),
        playerRepository = FakePlayerRepository(authRepository),
        statsRepository = FakeStatsRepository(latencyMillis = 0),
        aiRepository = aiRepository,
        teamsRepository = teamsRepository,
    )

    @Test
    fun buildTeams_showsAiTeamsWithEveryPlayer() = runTest {
        val viewModel = viewModel()

        viewModel.buildTeams()
        advanceUntilIdle()

        val state = viewModel.uiState.value as TeamsUiState.Ready
        assertTrue(state.generatedByAi)
        assertEquals(
            setOf("carlitos10", "mari.gol", "pedrito"),
            (state.teamA + state.teamB).map { it.nickname }.toSet(),
        )
        // maria también ataja: aparece marcada como arquera.
        assertTrue((state.teamA + state.teamB).first { it.id == "maria" }.isGoalkeeper)
    }

    @Test
    fun aiFailure_showsError_andLocalSplitIsMarkedWithoutAi() = runTest {
        aiRepository.fail = true
        val viewModel = viewModel()

        viewModel.buildTeams()
        advanceUntilIdle()
        assertEquals(TeamsUiState.Error(offline = false), viewModel.uiState.value)

        viewModel.useLocalSplit()

        val state = viewModel.uiState.value as TeamsUiState.Ready
        assertFalse(state.generatedByAi)
        assertEquals(3, state.teamA.size + state.teamB.size)
    }

    @Test
    fun withoutInternet_showsOfflineError() = runTest {
        aiRepository.offline = true
        val viewModel = viewModel()

        viewModel.buildTeams()
        advanceUntilIdle()

        assertEquals(TeamsUiState.Error(offline = true), viewModel.uiState.value)
    }

    @Test
    fun dismiss_returnsToIdle() = runTest {
        val viewModel = viewModel()
        viewModel.buildTeams()
        advanceUntilIdle()

        viewModel.dismiss()

        assertEquals(TeamsUiState.Idle, viewModel.uiState.value)
    }

    @Test
    fun shareTeams_savesThemForEveryPlayer() = runTest {
        val viewModel = viewModel()
        viewModel.buildTeams()
        advanceUntilIdle()
        val ready = viewModel.uiState.value as TeamsUiState.Ready
        assertEquals(ShareStatus.NOT_SHARED, ready.share)

        viewModel.shareTeams()
        advanceUntilIdle()

        assertEquals(ShareStatus.SHARED, (viewModel.uiState.value as TeamsUiState.Ready).share)
        val saved = teamsRepository.observeTeams(FakeMatchRepository.SEED_MATCH_ID).first()
        assertEquals(ready.teamA, saved?.teamA)
        assertEquals(ready.teamB, saved?.teamB)
        assertEquals(ready.explanation, saved?.explanation)
        assertTrue(saved!!.generatedByAi)
    }

    @Test
    fun regenerating_afterSharing_asksToShareAgain() = runTest {
        val viewModel = viewModel()
        viewModel.buildTeams()
        advanceUntilIdle()
        viewModel.shareTeams()
        advanceUntilIdle()

        viewModel.buildTeams()
        advanceUntilIdle()

        assertEquals(ShareStatus.NOT_SHARED, (viewModel.uiState.value as TeamsUiState.Ready).share)
    }

    @Test
    fun shareFailure_isShown_andCanRetry() = runTest {
        teamsRepository.failNextPublish = true
        val viewModel = viewModel()
        viewModel.buildTeams()
        advanceUntilIdle()

        viewModel.shareTeams()
        advanceUntilIdle()
        assertEquals(ShareStatus.FAILED, (viewModel.uiState.value as TeamsUiState.Ready).share)
        assertNull(teamsRepository.observeTeams(FakeMatchRepository.SEED_MATCH_ID).first())

        viewModel.shareTeams()
        advanceUntilIdle()
        assertEquals(ShareStatus.SHARED, (viewModel.uiState.value as TeamsUiState.Ready).share)
    }
}
