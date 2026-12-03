package com.vapsa.fulbazo.ui.match.detail

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeCourtRepository
import com.vapsa.fulbazo.data.repository.FakeJoinRequestRepository
import com.vapsa.fulbazo.data.repository.FakeMatchRepository
import com.vapsa.fulbazo.data.repository.FakePlayerRepository
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.NewMatch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.vapsa.fulbazo.domain.model.MatchStatus
import org.junit.Assert.assertFalse
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class MatchDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val authRepository = FakeAuthRepository(latencyMillis = 0)
    private val matchRepository = FakeMatchRepository(latencyMillis = 0)
    private val joinRequestRepository = FakeJoinRequestRepository(matchRepository = matchRepository, latencyMillis = 0)

    private suspend fun TestScope.viewModel(matchId: String): MatchDetailViewModel {
        authRepository.login("demo@fulbazo.com", "demo123")
        val viewModel = MatchDetailViewModel(
            matchId,
            authRepository,
            matchRepository,
            FakeCourtRepository(),
            FakePlayerRepository(authRepository),
            joinRequestRepository,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun demoHostedMatch(slots: Int = 10): String =
        matchRepository.createMatch(
            "demo",
            NewMatch("losa-cayma", FakeMatchRepository.inDays(1), slots = slots, level = MatchLevel.ANY),
        ).getOrThrow().id

    @Test
    fun unknownMatch_isNotFound() = runTest {
        val viewModel = viewModel("no-existe")

        assertTrue(viewModel.uiState.value.notFound)
    }

    @Test
    fun othersMatch_showsDataPlayersAndNoneRole() = runTest {
        val viewModel = viewModel(FakeMatchRepository.SEED_MATCH_ID)

        val state = viewModel.uiState.value
        assertEquals("Losa Deportiva Umacollo", state.match?.courtName)
        assertEquals(ViewerRole.NONE, state.role)
        assertEquals(listOf("carlitos10", "mari.gol", "pedrito"), state.players.map { it.player.nickname })
        assertTrue(state.players.first().isHost)
    }

    @Test
    fun requestToJoin_thenCancel() = runTest {
        val viewModel = viewModel(FakeMatchRepository.SEED_MATCH_ID)

        viewModel.requestToJoin()
        advanceUntilIdle()
        assertEquals(ViewerRole.REQUEST_PENDING, viewModel.uiState.value.role)
        assertEquals(MatchDetailMessage.REQUEST_SENT, viewModel.uiState.value.message)

        viewModel.cancelRequest()
        advanceUntilIdle()
        assertEquals(ViewerRole.NONE, viewModel.uiState.value.role)
    }

    @Test
    fun host_seesPendingRequests_andAcceptingAddsPlayer() = runTest {
        val matchId = demoHostedMatch()
        joinRequestRepository.sendRequest(matchId, "rodrigo")
        joinRequestRepository.sendRequest(matchId, "luis")
        val viewModel = viewModel(matchId)

        val state = viewModel.uiState.value
        assertEquals(ViewerRole.HOST, state.role)
        assertEquals(listOf("rodri", "lucho.arq"), state.pendingRequests.map { it.player.nickname })

        viewModel.respondToRequest(state.pendingRequests.first().requestId, accept = true)
        viewModel.respondToRequest(state.pendingRequests.last().requestId, accept = false)
        advanceUntilIdle()

        val updated = viewModel.uiState.value
        assertTrue(updated.pendingRequests.isEmpty())
        assertEquals(listOf("demo", "rodrigo"), updated.players.map { it.player.id })
    }

    @Test
    fun acceptingWhenFull_showsErrorAndKeepsRequest() = runTest {
        val matchId = demoHostedMatch(slots = 2)
        matchRepository.joinMatch(matchId, "carlos")
        joinRequestRepository.sendRequest(matchId, "rodrigo")
        val viewModel = viewModel(matchId)

        viewModel.respondToRequest(viewModel.uiState.value.pendingRequests.single().requestId, accept = true)
        advanceUntilIdle()

        assertEquals(MatchDetailError.MATCH_FULL, viewModel.uiState.value.error)
        assertEquals(1, viewModel.uiState.value.pendingRequests.size)
    }

    @Test
    fun player_canLeaveMatch() = runTest {
        matchRepository.joinMatch(FakeMatchRepository.SEED_MATCH_ID, "demo")
        val viewModel = viewModel(FakeMatchRepository.SEED_MATCH_ID)
        assertEquals(ViewerRole.PLAYER, viewModel.uiState.value.role)

        viewModel.leaveMatch()
        advanceUntilIdle()

        assertEquals(ViewerRole.NONE, viewModel.uiState.value.role)
        val match = matchRepository.observeMatches().first().first { it.id == FakeMatchRepository.SEED_MATCH_ID }
        assertTrue("demo" !in match.playerIds)
    }

    @Test
    fun pastMatch_isFinished() = runTest {
        val viewModel = viewModel("match-past-selva")

        val state = viewModel.uiState.value
        assertTrue(state.isFinished)
        assertEquals(ViewerRole.PLAYER, state.role)
        assertFalse(state.canFinish)
    }

    /** Partido que empezó hace media hora (todavía no pasan los 90 minutos). */
    private suspend fun inProgressMatch(hostId: String): String =
        matchRepository.createMatch(
            hostId,
            NewMatch("losa-cayma", LocalDateTime.now().minusMinutes(30), slots = 10, level = MatchLevel.ANY),
        ).getOrThrow().id

    @Test
    fun host_finishesStartedMatch_andCanRateRightAway() = runTest {
        val viewModel = viewModel(inProgressMatch("demo"))
        assertTrue(viewModel.uiState.value.canFinish)
        assertFalse(viewModel.uiState.value.isFinished)

        viewModel.finishMatch()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isFinished)
        assertFalse(state.canFinish)
        assertEquals(MatchDetailMessage.MATCH_FINISHED, state.message)
        assertEquals(MatchStatus.FINISHED, state.match?.status)
    }

    @Test
    fun futureMatch_cannotBeFinished() = runTest {
        val viewModel = viewModel(demoHostedMatch())

        assertFalse(viewModel.uiState.value.canFinish)
        viewModel.finishMatch()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isFinished)
    }

    @Test
    fun onlyTheHostCanFinish() = runTest {
        val matchId = inProgressMatch("carlos")
        matchRepository.joinMatch(matchId, "demo")
        val viewModel = viewModel(matchId)

        assertEquals(ViewerRole.PLAYER, viewModel.uiState.value.role)
        assertFalse(viewModel.uiState.value.canFinish)
        assertTrue(matchRepository.finishMatch(matchId, "demo").isFailure)
    }

    @Test
    fun cancelledMatch_cannotBeFinished() = runTest {
        val matchId = demoHostedMatch()
        matchRepository.cancelMatch(matchId, "demo")

        assertTrue(matchRepository.finishMatch(matchId, "demo").isFailure)
    }

    @Test
    fun host_startsTheMatchEarly_andCanFinishItRightAway() = runTest {
        val scheduled = LocalDateTime.now().plusHours(1).withNano(0)
        val matchId = matchRepository.createMatch(
            "demo",
            NewMatch("losa-cayma", scheduled, slots = 10, level = MatchLevel.ANY),
        ).getOrThrow().id
        val viewModel = viewModel(matchId)
        assertTrue(viewModel.uiState.value.canStartNow)
        assertFalse(viewModel.uiState.value.canFinish)

        viewModel.startMatchNow()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(MatchDetailMessage.MATCH_STARTED, state.message)
        assertFalse(state.canStartNow)
        assertTrue(state.canFinish)
        // Ya no se aceptan solicitudes ni se reprograma.
        assertFalse(state.isOpenForActions)
        assertEquals(scheduled, state.scheduledFor)
        assertTrue(state.startedEarlyAt!!.isBefore(scheduled))
        val stored = matchRepository.observeMatches().first().first { it.id == matchId }
        assertEquals(stored.startedAt, stored.dateTime)

        viewModel.finishMatch()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isFinished)
    }

    @Test
    fun startingEarly_isNotOffered_forFarMatches_orToPlayers() = runTest {
        val farMatch = demoHostedMatch()
        assertFalse(viewModel(farMatch).uiState.value.canStartNow)

        val soon = matchRepository.createMatch(
            "carlos",
            NewMatch("losa-sachaca", LocalDateTime.now().plusMinutes(30), slots = 10, level = MatchLevel.ANY),
        ).getOrThrow().id
        matchRepository.joinMatch(soon, "demo")
        val asPlayer = viewModel(soon)
        assertFalse(asPlayer.uiState.value.canStartNow)
        asPlayer.startMatchNow()
        advanceUntilIdle()
        assertEquals(null, matchRepository.observeMatches().first().first { it.id == soon }.startedAt)
    }
}
