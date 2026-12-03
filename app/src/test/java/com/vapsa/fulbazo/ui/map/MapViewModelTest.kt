package com.vapsa.fulbazo.ui.map

import com.vapsa.fulbazo.FakeLocationRepository
import com.vapsa.fulbazo.MainDispatcherRule
import com.vapsa.fulbazo.data.repository.FakeAuthRepository
import com.vapsa.fulbazo.data.repository.FakeCourtRepository
import com.vapsa.fulbazo.data.repository.FakeMatchRepository
import com.vapsa.fulbazo.data.repository.FakePlayerRepository
import com.vapsa.fulbazo.domain.model.Court
import com.vapsa.fulbazo.domain.model.GeoPoint
import com.vapsa.fulbazo.domain.repository.CourtRepository
import com.vapsa.fulbazo.domain.repository.CourtSyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.flow.map
import com.vapsa.fulbazo.domain.model.NewMatch
import org.junit.Rule
import org.junit.Test
import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.domain.model.MatchLevel
import com.vapsa.fulbazo.domain.model.MatchStatus
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun showsUpcomingOpenMatchesSortedByDate_withHostNickname() = runTest {
        val authRepository = FakeAuthRepository(latencyMillis = 0)
        val viewModel = MapViewModel(
            authRepository,
            FakeCourtRepository(),
            FakeMatchRepository(latencyMillis = 0),
            FakePlayerRepository(authRepository),
            FakeLocationRepository(),
            // Con un parámetro con nombre se usa el constructor principal (sin el reloj de cada minuto).
            mapsConfigured = true,
        )

        val state = viewModel.uiState.filter { !it.isLoading }.first()

        assertEquals(3, state.matches.size)
        assertTrue(state.matches.zipWithNext().all { (a, b) -> !a.dateTime.isAfter(b.dateTime) })
        assertEquals("carlitos10", state.matches.first().hostNickname)
        assertEquals("Losa Deportiva Umacollo", state.matches.first().courtName)
        assertEquals(8, state.courts.size)
        assertTrue("losa-umacollo" in state.courtIdsWithMatches)
    }

    @Test
    fun filterByCourt_showsOnlyItsMatches_andTogglesOff() = runTest {
        val authRepository = FakeAuthRepository(latencyMillis = 0)
        val viewModel = MapViewModel(
            authRepository,
            FakeCourtRepository(),
            FakeMatchRepository(latencyMillis = 0),
            FakePlayerRepository(authRepository),
            FakeLocationRepository(),
            // Con un parámetro con nombre se usa el constructor principal (sin el reloj de cada minuto).
            mapsConfigured = true,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.matchCountByCourt["losa-cayma"])
        // El menú del filtro lista las losas en orden alfabético.
        val names = viewModel.uiState.value.filterCourts.map { it.name.lowercase() }
        assertEquals(names.sorted(), names)

        viewModel.onFilterCourt("losa-cayma")
        advanceUntilIdle()
        assertEquals(listOf("losa-cayma"), viewModel.uiState.value.matches.map { it.courtId })

        // Elegir otra vez la misma losa la mantiene; "Todas" quita el filtro.
        viewModel.onFilterCourt("losa-cayma")
        advanceUntilIdle()
        assertEquals(listOf("losa-cayma"), viewModel.uiState.value.matches.map { it.courtId })
        viewModel.onFilterCourt(null)
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.matches.size)
    }

    @Test
    fun openAndCloseCourtSheet() = runTest {
        val authRepository = FakeAuthRepository(latencyMillis = 0)
        val viewModel = MapViewModel(
            authRepository,
            FakeCourtRepository(),
            FakeMatchRepository(latencyMillis = 0),
            FakePlayerRepository(authRepository),
            FakeLocationRepository(),
            // Con un parámetro con nombre se usa el constructor principal (sin el reloj de cada minuto).
            mapsConfigured = true,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.openCourt("losa-melgar")
        advanceUntilIdle()
        assertEquals("losa-melgar", viewModel.uiState.value.openedCourtId)

        viewModel.closeCourt()
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.openedCourtId)
    }

    private fun viewModelWith(location: FakeLocationRepository, mapsConfigured: Boolean = true): MapViewModel {
        val authRepository = FakeAuthRepository(latencyMillis = 0)
        return MapViewModel(
            authRepository,
            FakeCourtRepository(),
            FakeMatchRepository(latencyMillis = 0),
            FakePlayerRepository(authRepository),
            location,
            mapsConfigured = mapsConfigured,
        )
    }

    @Test
    fun withoutPermission_sortsByDate_andDoesNotAskForLocation() = runTest {
        val location = FakeLocationRepository(CAYMA)
        val viewModel = viewModelWith(location)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.onLocationPermissionChanged(granted = false)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LocationPermission.DENIED, state.locationPermission)
        assertFalse(state.sortedByDistance)
        assertEquals(0, location.requests)
        assertEquals(listOf("losa-umacollo", "losa-cayma", "losa-melgar"), state.matches.map { it.courtId })
        assertTrue(state.matches.all { it.distanceKm == null })
    }

    @Test
    fun withPermission_sortsNearestFirst_andShowsDistance() = runTest {
        val location = FakeLocationRepository(CAYMA)
        val viewModel = viewModelWith(location)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.onLocationPermissionChanged(granted = true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LocationPermission.GRANTED, state.locationPermission)
        assertEquals(CAYMA, state.userLocation)
        assertTrue(state.sortedByDistance)
        // Cayma (0 km), Umacollo (~2.4 km) y Mariano Melgar (~4.8 km), aunque Umacollo sea antes.
        assertEquals(listOf("losa-cayma", "losa-umacollo", "losa-melgar"), state.matches.map { it.courtId })
        assertEquals(0.0, state.matches[0].distanceKm!!, 0.01)
        assertEquals(2.4, state.matches[1].distanceKm!!, 0.1)
        assertEquals(4.8, state.matches[2].distanceKm!!, 0.1)
    }

    @Test
    fun permissionGrantedButNoLocation_keepsDateOrder() = runTest {
        val viewModel = viewModelWith(FakeLocationRepository(location = null))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.onLocationPermissionChanged(granted = true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LocationPermission.GRANTED, state.locationPermission)
        assertNull(state.userLocation)
        assertEquals(listOf("losa-umacollo", "losa-cayma", "losa-melgar"), state.matches.map { it.courtId })
    }

    @Test
    fun revokingPermission_forgetsLocation() = runTest {
        val location = FakeLocationRepository(CAYMA)
        val viewModel = viewModelWith(location)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        viewModel.onLocationPermissionChanged(granted = true)
        advanceUntilIdle()
        // Volver a la pantalla con permiso no vuelve a pedir la ubicación.
        viewModel.onLocationPermissionChanged(granted = true)
        advanceUntilIdle()
        assertEquals(1, location.requests)

        viewModel.onLocationPermissionChanged(granted = false)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.userLocation)
        assertFalse(viewModel.uiState.value.sortedByDistance)
    }

    @Test
    fun filterKeepsDistance() = runTest {
        val viewModel = viewModelWith(FakeLocationRepository(CAYMA))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        viewModel.onLocationPermissionChanged(granted = true)
        viewModel.onFilterCourt("losa-melgar")
        advanceUntilIdle()

        val matches = viewModel.uiState.value.matches
        assertEquals(listOf("losa-melgar"), matches.map { it.courtId })
        assertEquals(4.8, matches.single().distanceKm!!, 0.1)
    }

    @Test
    fun withoutMapsKey_reportsMapUnavailable() = runTest {
        val viewModel = viewModelWith(FakeLocationRepository(), mapsConfigured = false)
        assertFalse(viewModel.uiState.value.mapsAvailable)
        val loaded = viewModel.uiState.filter { !it.isLoading }.first()
        assertFalse(loaded.mapsAvailable)
        assertEquals(3, loaded.matches.size)
    }

    /** Losas que se pueden "desconectar" para probar el aviso de sin conexión. */
    private class OfflineCourts(private val saved: List<Court>) : CourtRepository {
        override fun observeCourts(): Flow<List<Court>> = flowOf(saved)
        override val syncStatus = MutableStateFlow(CourtSyncStatus.OFFLINE)
        var refreshCalls = 0
        override suspend fun refresh(): Result<Unit> {
            refreshCalls++
            syncStatus.value = CourtSyncStatus.UP_TO_DATE
            return Result.success(Unit)
        }
    }

    private fun viewModelWithCourts(courts: CourtRepository): MapViewModel {
        val authRepository = FakeAuthRepository(latencyMillis = 0)
        return MapViewModel(
            authRepository,
            courts,
            FakeMatchRepository(latencyMillis = 0),
            FakePlayerRepository(authRepository),
            FakeLocationRepository(),
            // Con un parámetro con nombre se usa el constructor principal (sin el reloj de cada minuto).
            mapsConfigured = true,
        )
    }

    @Test
    fun offlineWithSavedCourts_showsBanner_andRetryRefreshes() = runTest {
        val courts = OfflineCourts(FakeCourtRepository.COURTS)
        val viewModel = viewModelWithCourts(courts)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showingSavedCourts)
        assertFalse(viewModel.uiState.value.courtsUnavailable)

        viewModel.retryCourts()
        advanceUntilIdle()

        assertEquals(1, courts.refreshCalls)
        assertFalse(viewModel.uiState.value.showingSavedCourts)
    }

    @Test
    fun offlineWithoutSavedCourts_showsError() = runTest {
        val viewModel = viewModelWithCourts(OfflineCourts(emptyList()))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.courtsUnavailable)
        assertFalse(viewModel.uiState.value.showingSavedCourts)
    }

    @Test
    fun filterByDistrict_showsItsCourtsAndMatches_andClearsCourtFromOtherDistrict() = runTest {
        val authRepository = FakeAuthRepository(latencyMillis = 0)
        val viewModel = MapViewModel(
            authRepository,
            FakeCourtRepository(),
            FakeMatchRepository(latencyMillis = 0),
            FakePlayerRepository(authRepository),
            FakeLocationRepository(),
            // Con un parámetro con nombre se usa el constructor principal (sin el reloj de cada minuto).
            mapsConfigured = true,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()
        assertEquals(8, viewModel.uiState.value.districts.size)

        viewModel.onFilterCourt("losa-umacollo")
        viewModel.onFilterDistrict("Cayma")
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertNull(state.selectedCourtId) // Cambiar de distrito vuelve la losa a "Todas".
        assertEquals(listOf("losa-cayma"), state.visibleCourts.map { it.id })
        assertEquals(listOf("losa-cayma"), state.matches.map { it.courtId })
        assertTrue(state.isFiltered)

        // Elegir una losa del distrito no quita el distrito.
        viewModel.onFilterCourt("losa-cayma")
        viewModel.onFilterDistrict("Cayma")
        advanceUntilIdle()
        assertEquals("losa-cayma", viewModel.uiState.value.selectedCourtId)
        assertEquals("Cayma", viewModel.uiState.value.selectedDistrict)

        viewModel.clearFilters()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isFiltered)
        assertEquals(3, viewModel.uiState.value.matches.size)
    }

    private val activityNow = LocalDateTime.of(2026, 12, 5, 18, 0)

    private fun activityMatch(id: String, start: LocalDateTime, status: MatchStatus = MatchStatus.OPEN) =
        Match(id, "losa-$id", "host", start, 10, MatchLevel.ANY, status, listOf("host"))

    @Test
    fun occupiedCourts_inProgressOrStartingWithinAnHour_notCancelledOrPast() {
        val now = activityNow
        val matches = listOf(
            activityMatch("en-curso", now.minusMinutes(30)),
            activityMatch("en-media-hora", now.plusMinutes(30)),
            activityMatch("en-dos-horas", now.plusHours(2)),
            activityMatch("terminado", now.minusMinutes(90)),
            activityMatch("cancelado", now.plusMinutes(10), MatchStatus.CANCELLED),
        )

        assertEquals(setOf("losa-en-curso", "losa-en-media-hora"), occupiedCourtIds(matches, now))
    }

    @Test
    fun courtActivity_separatesInPlayFromStartingSoon() {
        val now = activityNow
        val matches = listOf(
            activityMatch("en-curso", now.minusMinutes(30)),
            activityMatch("empieza-ya", now),
            activityMatch("en-media-hora", now.plusMinutes(30)),
            activityMatch("en-una-hora", now.plusMinutes(60)),
        )
        assertEquals(
            mapOf(
                "losa-en-curso" to CourtActivity.IN_PLAY,
                "losa-empieza-ya" to CourtActivity.IN_PLAY,
                "losa-en-media-hora" to CourtActivity.STARTING_SOON,
            ),
            courtActivity(matches, now),
        )
    }

    @Test
    fun aMatchTheHostAlreadyFinished_freesTheCourt_evenBefore90Minutes() {
        // Antes se seguía pintando en rojo hasta cumplir los 90 minutos.
        val finished = activityMatch("finalizado", activityNow.minusMinutes(40), MatchStatus.FINISHED)
        assertEquals(emptyMap<String, CourtActivity>(), courtActivity(listOf(finished), activityNow))
    }

    @Test
    fun aCourtWithAMatchInPlayAndAnotherSoon_isInPlay() {
        val matches = listOf(
            Match("a", "losa-x", "host", activityNow.minusMinutes(60), 10, MatchLevel.ANY, MatchStatus.OPEN, listOf("host")),
            Match("b", "losa-x", "host", activityNow.plusMinutes(40), 10, MatchLevel.ANY, MatchStatus.OPEN, listOf("host")),
        )
        assertEquals(mapOf("losa-x" to CourtActivity.IN_PLAY), courtActivity(matches, activityNow))
    }

    @Test
    fun mapColorsFollowTheClock_withoutNewData() = runTest {
        // Partido a las 18:30: a las 18:00 la losa va en ámbar; con el reloj a las 18:40, en rojo.
        val authRepository = FakeAuthRepository(latencyMillis = 0)
        val matchRepository = FakeMatchRepository(latencyMillis = 0)
        val match = matchRepository.createMatch(
            "carlos",
            NewMatch("losa-zamacola", LocalDateTime.now().plusMinutes(30), slots = 10, level = MatchLevel.ANY),
        ).getOrThrow()
        var clock = LocalDateTime.now()
        val ticks = MutableStateFlow(0)
        val viewModel = MapViewModel(
            authRepository,
            FakeCourtRepository(),
            matchRepository,
            FakePlayerRepository(authRepository),
            FakeLocationRepository(),
            now = { clock },
            ticker = ticks.map { },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()
        assertTrue(match.courtId in viewModel.uiState.value.soonCourtIds)
        assertFalse(match.courtId in viewModel.uiState.value.occupiedCourtIds)

        clock = clock.plusMinutes(40)
        ticks.value = 1
        advanceUntilIdle()
        assertTrue(match.courtId in viewModel.uiState.value.occupiedCourtIds)
        assertFalse(match.courtId in viewModel.uiState.value.soonCourtIds)
    }

    private companion object {
        /** Plaza de Cayma, donde está la losa de Cayma. */
        val CAYMA = GeoPoint(-16.3720, -71.5450)
    }
}
