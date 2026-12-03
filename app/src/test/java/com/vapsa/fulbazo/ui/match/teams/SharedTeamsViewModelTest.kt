package com.vapsa.fulbazo.ui.match.teams

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeMatchRepository
import com.vapsa.fulbazo.data.repository.FakeTeamsRepository
import com.vapsa.fulbazo.domain.model.SharedTeams
import com.vapsa.fulbazo.domain.model.TeamMember
import com.vapsa.fulbazo.domain.model.TeamSide
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SharedTeamsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val authRepository = FakeAuthRepository(latencyMillis = 0)
    private val matchRepository = FakeMatchRepository(latencyMillis = 0)
    private val teamsRepository = FakeTeamsRepository(latencyMillis = 0)

    /** demo jugó el partido de Sachaca (con carlos, jose y pedro). */
    private val playedMatch = "match-past-sachaca"

    private fun teams(explanation: String = "Parejos en ataque y defensa") = SharedTeams(
        teamA = listOf(TeamMember("demo", "demo", false), TeamMember("jose", "jose.p", true)),
        teamB = listOf(TeamMember("carlos", "carlitos10", false), TeamMember("pedro", "pedrito", false)),
        explanation = explanation,
        generatedByAi = true,
    )

    private suspend fun viewModel(matchId: String): SharedTeamsViewModel {
        authRepository.login("demo@fulbazo.com", "demo123")
        return SharedTeamsViewModel(matchId, authRepository, matchRepository, teamsRepository)
    }

    @Test
    fun player_seesTheSharedTeams_andTheirOwnSide_inRealTime() = runTest {
        val viewModel = viewModel(playedMatch)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.teams)

        teamsRepository.publishTeams(playedMatch, teams())
        advanceUntilIdle()
        assertEquals("Parejos en ataque y defensa", viewModel.uiState.value.teams?.explanation)
        assertEquals(TeamSide.A, viewModel.uiState.value.mySide)

        // El anfitrión los vuelve a armar: se actualiza para todos.
        val swapped = teams("Nueva versión").let { it.copy(teamA = it.teamB, teamB = it.teamA) }
        teamsRepository.publishTeams(playedMatch, swapped)
        advanceUntilIdle()
        assertEquals("Nueva versión", viewModel.uiState.value.teams?.explanation)
        assertEquals(TeamSide.B, viewModel.uiState.value.mySide)
    }

    @Test
    fun someoneWhoDoesNotPlay_doesNotSeeTheTeams() = runTest {
        teamsRepository.publishTeams(FakeMatchRepository.SEED_MATCH_ID, teams())
        val viewModel = viewModel(FakeMatchRepository.SEED_MATCH_ID)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.teams)
        assertNull(viewModel.uiState.value.mySide)
    }

    @Test
    fun sideOf_findsThePlayer() {
        val teams = teams()
        assertEquals(TeamSide.A, teams.sideOf("jose"))
        assertEquals(TeamSide.B, teams.sideOf("pedro"))
        assertNull(teams.sideOf("valeria"))
        assertNull(teams.sideOf(null))
    }
}
