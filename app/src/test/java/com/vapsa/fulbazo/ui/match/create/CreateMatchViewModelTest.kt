package com.vapsa.fulbazo.ui.match.create

import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeCourtRepository
import com.vapsa.fulbazo.data.repository.FakeFriendRepository
import com.vapsa.fulbazo.data.repository.FakeGroupRepository
import com.vapsa.fulbazo.data.repository.FakeInvitationRepository
import com.vapsa.fulbazo.data.repository.FakeMatchRepository
import com.vapsa.fulbazo.data.repository.FakePlayerRepository
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.NewMatch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertNull

class CreateMatchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = LocalDateTime.of(2026, 11, 10, 12, 0)
    private val authRepository = FakeAuthRepository(latencyMillis = 0)
    private val matchRepository = FakeMatchRepository(latencyMillis = 0)
    private val invitationRepository = FakeInvitationRepository(latencyMillis = 0)

    private suspend fun viewModel(initialCourtId: String? = null): CreateMatchViewModel {
        authRepository.login("demo@fulbazo.com", "demo123")
        return CreateMatchViewModel(
            authRepository = authRepository,
            courtRepository = FakeCourtRepository(),
            matchRepository = matchRepository,
            playerRepository = FakePlayerRepository(authRepository),
            friendRepository = FakeFriendRepository(latencyMillis = 0),
            groupRepository = FakeGroupRepository(latencyMillis = 0),
            invitationRepository = invitationRepository,
            now = { now },
            initialCourtId = initialCourtId,
        )
    }

    private fun CreateMatchViewModel.fillValid() {
        onCourtSelected("losa-cayma")
        onDateChange(LocalDate.of(2026, 11, 12))
        onTimeChange(LocalTime.of(19, 0))
    }

    /** Partido de otro anfitrión en Cayma el 12/11 de 19:00 a 20:30. */
    private suspend fun caymaMatchAt7pm() = matchRepository.createMatch(
        "carlos",
        NewMatch("losa-cayma", LocalDateTime.of(2026, 11, 12, 19, 0), slots = 10, level = MatchLevel.ANY),
    ).getOrThrow()

    @Test
    fun overlappingMatch_isAConflict_andBlocksCreation() = runTest {
        caymaMatchAt7pm()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onCourtSelected("losa-cayma")
        viewModel.onDateChange(LocalDate.of(2026, 11, 12))
        viewModel.onTimeChange(LocalTime.of(20, 0)) // Se cruza con el de las 19:00.
        assertEquals(LocalDateTime.of(2026, 11, 12, 19, 0), viewModel.uiState.value.courtConflict?.dateTime)
        assertTrue("losa-cayma" in viewModel.uiState.value.busyCourtIds)

        val before = matchRepository.observeMatches().first().size
        viewModel.createMatch()
        advanceUntilIdle()
        assertTrue(CreateMatchError.COURT_BUSY in viewModel.uiState.value.errors)
        assertEquals(before, matchRepository.observeMatches().first().size)
    }

    @Test
    fun matchRightAfterTheOtherEnds_orOnAnotherCourt_isFine() = runTest {
        caymaMatchAt7pm()
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onCourtSelected("losa-cayma")
        viewModel.onDateChange(LocalDate.of(2026, 11, 12))

        viewModel.onTimeChange(LocalTime.of(20, 30)) // Empieza justo cuando termina el otro.
        assertNull(viewModel.uiState.value.courtConflict)
        viewModel.onTimeChange(LocalTime.of(17, 30)) // Termina justo cuando empieza el otro.
        assertNull(viewModel.uiState.value.courtConflict)

        viewModel.onTimeChange(LocalTime.of(19, 0))
        viewModel.onCourtSelected("losa-sachaca")
        assertNull(viewModel.uiState.value.courtConflict)
    }

    @Test
    fun cancelledMatch_doesNotBlockTheCourt() = runTest {
        // Cancelar solo se puede antes de que empiece (con la hora real).
        val date = LocalDate.now().plusDays(2)
        val other = matchRepository.createMatch(
            "carlos",
            NewMatch("losa-cayma", date.atTime(19, 0), slots = 10, level = MatchLevel.ANY),
        ).getOrThrow()
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onCourtSelected("losa-cayma")
        viewModel.onDateChange(date)
        viewModel.onTimeChange(LocalTime.of(19, 30))
        advanceUntilIdle()
        assertEquals(other.id, viewModel.uiState.value.courtConflict?.id)

        matchRepository.cancelMatch(other.id, "carlos")
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.courtConflict)
    }

    @Test
    fun courtTakenRightBeforeSaving_blocksCreation() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.fillValid()
        assertNull(viewModel.uiState.value.courtConflict)

        // Otro jugador toma la losa justo antes de guardar.
        caymaMatchAt7pm()
        viewModel.createMatch()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.createdMatchId)
        assertTrue(CreateMatchError.COURT_BUSY in viewModel.uiState.value.errors)
        assertTrue(matchRepository.observeMatches().first().none { it.courtId == "losa-cayma" && it.hostId == "demo" })
    }

    @Test
    fun picker_searchesByNameAddressOrDistrict_ignoringAccents() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onCourtQueryChange("zamacola")
        assertEquals(listOf("losa-zamacola"), viewModel.uiState.value.pickerCourts.map { it.id })
        viewModel.onCourtQueryChange("simón bolívar")
        assertEquals(listOf("losa-melgar"), viewModel.uiState.value.pickerCourts.map { it.id })
        viewModel.onCourtQueryChange("bustamante rivero")
        assertEquals(listOf("losa-bustamante"), viewModel.uiState.value.pickerCourts.map { it.id })
        viewModel.onCourtQueryChange("no existe")
        assertTrue(viewModel.uiState.value.pickerCourts.isEmpty())
    }

    @Test
    fun picker_filtersByDistrict_andTogglesOff() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(8, viewModel.uiState.value.districts.size)

        viewModel.onCourtDistrictChange("Sachaca")
        assertEquals(listOf("losa-sachaca"), viewModel.uiState.value.pickerCourts.map { it.id })
        viewModel.onCourtDistrictChange("Sachaca")
        assertNull(viewModel.uiState.value.courtDistrict)
        assertEquals(8, viewModel.uiState.value.pickerCourts.size)
    }

    @Test
    fun picker_keepsTheCourtFromCreateHere() = runTest {
        val viewModel = viewModel(initialCourtId = "losa-melgar")
        advanceUntilIdle()

        viewModel.onCourtDistrictChange("Cayma")
        viewModel.onCourtQueryChange("cayma")
        assertEquals("losa-melgar", viewModel.uiState.value.courtId)
    }

    @Test
    fun loadsCourtsFriendsAndGroups() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(8, state.courts.size)
        assertEquals(setOf("carlos", "maria"), state.friends.map { it.id }.toSet())
        assertEquals(1, state.groups.size)
    }

    @Test
    fun selectingCourt_byId_setsSelectedCourt_andIgnoresUnknownIds() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onCourtSelected("no-existe")
        assertEquals(null, viewModel.uiState.value.selectedCourt)

        viewModel.onCourtSelected("losa-sachaca")
        assertEquals("Losa Deportiva Sachaca", viewModel.uiState.value.selectedCourt?.name)
    }

    @Test
    fun initialCourt_isPreselected_onlyIfItExists() = runTest {
        val viewModel = viewModel(initialCourtId = "losa-melgar")
        advanceUntilIdle()
        assertEquals("Losa Deportiva Mariano Melgar", viewModel.uiState.value.selectedCourt?.name)

        val invalid = viewModel(initialCourtId = "no-existe")
        advanceUntilIdle()
        assertEquals(null, invalid.uiState.value.courtId)
    }

    @Test
    fun emptyForm_onlyAsksForTheCourt_becauseTheScheduleIsProposed() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.createMatch()

        assertEquals(setOf(CreateMatchError.COURT_REQUIRED), viewModel.uiState.value.errors)
    }

    @Test
    fun opening_proposesTheNextFreeHour_today() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        // Son las 12:00: se propone la 1:00 p. m. del mismo día.
        assertEquals(LocalDate.of(2026, 11, 10), viewModel.uiState.value.date)
        assertEquals(LocalTime.of(13, 0), viewModel.uiState.value.time)
    }

    @Test
    fun pastHourToday_isMarked_andChangingTheDayFreesIt() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onDateChange(LocalDate.of(2026, 11, 10))
        viewModel.onTimeChange(LocalTime.of(9, 0))
        val state = viewModel.uiState.value
        assertTrue(state.isInPast)
        assertEquals(TimeSlotStatus.PAST, state.timeStatus(LocalTime.of(9, 0)))
        assertEquals(TimeSlotStatus.AVAILABLE, state.timeStatus(LocalTime.of(18, 0)))

        viewModel.onDateChange(LocalDate.of(2026, 11, 11))
        assertEquals(false, viewModel.uiState.value.isInPast)
    }

    @Test
    fun busyHours_followTheChosenCourt() = runTest {
        caymaMatchAt7pm()
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onDateChange(LocalDate.of(2026, 11, 12))
        // Sin losa todavía no hay choques.
        assertEquals(TimeSlotStatus.AVAILABLE, viewModel.uiState.value.timeStatus(LocalTime.of(19, 0)))

        viewModel.onCourtSelected("losa-cayma")
        val state = viewModel.uiState.value
        assertEquals(TimeSlotStatus.BUSY, state.timeStatus(LocalTime.of(18, 0)))
        assertEquals(TimeSlotStatus.BUSY, state.timeStatus(LocalTime.of(20, 0)))
        assertEquals(TimeSlotStatus.AVAILABLE, state.timeStatus(LocalTime.of(21, 0)))
    }

    @Test
    fun pastDateTime_isRejected() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.fillValid()
        viewModel.onDateChange(LocalDate.of(2026, 11, 10))
        viewModel.onTimeChange(LocalTime.of(11, 0))

        viewModel.createMatch()

        assertTrue(CreateMatchError.DATE_IN_PAST in viewModel.uiState.value.errors)
    }

    @Test
    fun slots_stayWithinLimits() = runTest {
        val viewModel = viewModel()
        viewModel.onSlotsChange(100)
        assertEquals(NewMatch.MAX_SLOTS, viewModel.uiState.value.slots)
        viewModel.onSlotsChange(0)
        assertEquals(NewMatch.MIN_SLOTS, viewModel.uiState.value.slots)
    }

    @Test
    fun createMatch_userIsHost_andFriendsAndGroupMembersAreInvited() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.fillValid()
        viewModel.onLevelChange(MatchLevel.BEGINNER)
        viewModel.onToggleFriend("carlos")
        viewModel.onToggleGroup("group-pichanga") // carlos y maria: carlos no se duplica

        viewModel.createMatch()
        advanceUntilIdle()

        val matchId = viewModel.uiState.value.createdMatchId
        assertNotNull(matchId)
        val match = matchRepository.observeMatches().first().first { it.id == matchId }
        assertEquals("demo", match.hostId)
        assertEquals(listOf("demo"), match.playerIds)
        assertEquals(MatchLevel.BEGINNER, match.level)
        assertEquals(1, invitationRepository.observeReceived("carlos").first().size)
        assertEquals(1, invitationRepository.observeReceived("maria").first().size)
    }
}
