package com.vapsa.fulbazo.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vapsa.fulbazo.BuildConfig
import com.vapsa.fulbazo.domain.model.Court
import com.vapsa.fulbazo.domain.model.GeoPoint
import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.domain.model.location
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.CourtRepository
import com.vapsa.fulbazo.domain.repository.CourtSyncStatus
import com.vapsa.fulbazo.domain.repository.LocationRepository
import com.vapsa.fulbazo.domain.repository.MatchRepository
import com.vapsa.fulbazo.domain.repository.PlayerRepository
import com.vapsa.fulbazo.ui.match.MatchItem
import com.vapsa.fulbazo.ui.match.toItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject

/** Estado del permiso de ubicación, visto por la pantalla. */
enum class LocationPermission {
    /** Todavía no lo sabemos (la pantalla lo informa al abrirse). */
    UNKNOWN,
    GRANTED,
    DENIED,
}

/**
 * Estado de la pantalla principal: losas en el mapa y partidos próximos debajo.
 */
data class MapUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val courts: List<Court> = emptyList(),
    /**
     * Partidos próximos, ya filtrados por [selectedCourtId] si hay uno elegido.
     * Con tu ubicación van del más cercano al más lejano; sin ella, por fecha.
     */
    val matches: List<MatchItem> = emptyList(),
    /** Cantidad de partidos próximos por losa (para el filtro y los marcadores). */
    val matchCountByCourt: Map<String, Int> = emptyMap(),
    /** Losa elegida en el filtro de "Partidos cercanos", o `null` para ver todas. */
    val selectedCourtId: String? = null,
    /** Distrito elegido en el filtro, o `null` para ver todos. Se combina con la losa. */
    val selectedDistrict: String? = null,
    /** Losas con un partido en juego ahora mismo: en el mapa van en rojo. */
    val occupiedCourtIds: Set<String> = emptySet(),
    /** Losas con un partido que empieza dentro de la próxima hora: en ámbar. Las demás, en verde. */
    val soonCourtIds: Set<String> = emptySet(),
    /** Losa abierta en la hoja de detalle, o `null` si está cerrada. */
    val openedCourtId: String? = null,
    val locationPermission: LocationPermission = LocationPermission.UNKNOWN,
    /** Tu ubicación, o `null` si no hay permiso o no se pudo obtener. */
    val userLocation: GeoPoint? = null,
    /** `false` si falta la clave de Google Maps: se muestra un aviso en lugar del mapa. */
    val mapsAvailable: Boolean = true,
    /** Estado de la descarga de losas (con caché local). */
    val courtSync: CourtSyncStatus = CourtSyncStatus.UP_TO_DATE,
) {
    /** Sin conexión, pero con losas guardadas: se muestran con un aviso. */
    val courtSyncError: Boolean get() = courtSync in setOf(
        CourtSyncStatus.OFFLINE, CourtSyncStatus.PERMISSION_DENIED, CourtSyncStatus.FAILED,
    )
    val showingSavedCourts: Boolean get() = courtSyncError && courts.isNotEmpty()

    /** Primera vez sin conexión: no hay losas guardadas que mostrar. */
    val courtsUnavailable: Boolean get() = courtSyncError && courts.isEmpty()

    /** Descargando las losas por primera vez. */
    val courtsLoading: Boolean get() = courtSync == CourtSyncStatus.SYNCING && courts.isEmpty()

    /** Ids de las losas que tienen al menos un partido próximo. */
    val courtIdsWithMatches: Set<String>
        get() = matchCountByCourt.filterValues { it > 0 }.keys

    /** Distritos que tienen losas, en orden alfabético (para el filtro). */
    val districts: List<String>
        get() = courts.map { it.district }.filter { it.isNotBlank() }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)

    /** Losas del distrito elegido (todas si no hay distrito): las del mapa y del filtro. */
    val visibleCourts: List<Court>
        get() = if (selectedDistrict == null) courts else courts.filter { it.district == selectedDistrict }

    /** Losas que aparecen en el menú del filtro, en orden alfabético. */
    val filterCourts: List<Court>
        get() = visibleCourts.sortedBy { it.name.lowercase() }

    /** Hay algún filtro puesto (losa o distrito). */
    val isFiltered: Boolean get() = selectedCourtId != null || selectedDistrict != null

    val sortedByDistance: Boolean get() = userLocation != null
}

@HiltViewModel
class MapViewModel(
    authRepository: AuthRepository,
    private val courtRepository: CourtRepository,
    matchRepository: MatchRepository,
    playerRepository: PlayerRepository,
    private val locationRepository: LocationRepository,
    private val mapsConfigured: Boolean = true,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
    /** Cada cuánto se revisa qué losas están en juego (aunque no cambien los datos); las pruebas no lo repiten. */
    private val ticker: Flow<Unit> = flowOf(Unit),
) : ViewModel() {

    /** Constructor que usa Hilt; las pruebas usan el principal para fijar la hora y los tiempos. */
    @Inject constructor(
        authRepository: AuthRepository,
        courtRepository: CourtRepository,
        matchRepository: MatchRepository,
        playerRepository: PlayerRepository,
        locationRepository: LocationRepository,
    ) : this(
        authRepository = authRepository,
        courtRepository = courtRepository,
        matchRepository = matchRepository,
        playerRepository = playerRepository,
        locationRepository = locationRepository,
        mapsConfigured = BuildConfig.HAS_MAPS_API_KEY,
        now = { LocalDateTime.now() },
        ticker = minuteTicker(),
    )

    private val selectedCourtId = MutableStateFlow<String?>(null)
    private val selectedDistrict = MutableStateFlow<String?>(null)
    private val openedCourtId = MutableStateFlow<String?>(null)
    private val permission = MutableStateFlow(LocationPermission.UNKNOWN)
    private val userLocation = MutableStateFlow<GeoPoint?>(null)
    private var locationJob: Job? = null

    private val reloadMatches = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content = reloadMatches.flatMapLatest {
        combine(
            courtRepository.observeCourts(),
            // Con el reloj, una losa pasa a roja cuando empieza el partido y vuelve a verde al terminar.
            combine(matchRepository.observeMatches(), ticker) { matches, _ -> matches },
            playerRepository.observePlayers(),
            authRepository.currentUser,
            userLocation,
        ) { courts, matches, players, user, location ->
            val courtsById = courts.associateBy { it.id }
            val activity = courtActivity(matches, now())
            val upcoming = matches
                .filter { it.status == MatchStatus.OPEN && it.dateTime.isAfter(now()) }
                .map { match ->
                    match.toItem(courtsById, players, user?.id).copy(
                        distanceKm = location?.let { courtsById[match.courtId]?.location?.distanceKmTo(it) },
                    )
                }
                .sortedNearestFirst()
            MapUiState(
                isLoading = false,
                courts = courts,
                matches = upcoming,
                matchCountByCourt = upcoming.groupingBy { it.courtId }.eachCount(),
                occupiedCourtIds = activity.filterValues { it == CourtActivity.IN_PLAY }.keys,
                soonCourtIds = activity.filterValues { it == CourtActivity.STARTING_SOON }.keys,
                userLocation = location,
            )
        }
            .catch { emit(MapUiState(isLoading = false, loadFailed = true)) }
    }

    private val filters = combine(selectedCourtId, selectedDistrict, ::Pair)

    val uiState: StateFlow<MapUiState> = combine(
        content,
        filters,
        openedCourtId,
        permission,
        courtRepository.syncStatus,
    ) { state, (selected, district), opened, permission, courtSync ->
        state.copy(
            courtSync = courtSync,
            matches = when {
                selected != null -> state.matches.filter { it.courtId == selected }
                district != null -> state.matches.filter { it.district == district }
                else -> state.matches
            },
            selectedCourtId = selected,
            selectedDistrict = district,
            openedCourtId = opened,
            locationPermission = permission,
            mapsAvailable = mapsConfigured,
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MapUiState(mapsAvailable = mapsConfigured),
        )

    /**
     * La pantalla informa si hay permiso de ubicación (al abrirse, al volver de
     * Ajustes o al responder el diálogo). Con permiso, busca tu ubicación.
     */
    fun onLocationPermissionChanged(granted: Boolean) {
        permission.value = if (granted) LocationPermission.GRANTED else LocationPermission.DENIED
        if (!granted) {
            locationJob?.cancel()
            userLocation.value = null
        } else if (userLocation.value == null && locationJob?.isActive != true) {
            locationJob = viewModelScope.launch {
                userLocation.value = locationRepository.currentLocation()
            }
        }
    }

    /** Filtra "Partidos cercanos" por losa; tocar la misma losa otra vez quita el filtro. */
    /** "Reintentar" del aviso de losas sin conexión. */
    fun retryMatchFeed() { reloadMatches.update { it + 1 } }

    fun retryCourts() {
        viewModelScope.launch { courtRepository.refresh() }
    }

    /** Filtra por una losa; `null` es "Todas". */
    fun onFilterCourt(courtId: String?) {
        selectedCourtId.value = courtId
    }

    /** Filtra por distrito (`null` es "Todos"). Cambiar de distrito vuelve la losa a "Todas". */
    fun onFilterDistrict(district: String?) {
        if (district == selectedDistrict.value) return
        selectedDistrict.value = district
        selectedCourtId.value = null
    }

    /** Quita los dos filtros. */
    fun clearFilters() {
        selectedCourtId.value = null
        selectedDistrict.value = null
    }

    /** Abre la hoja con el detalle de la losa (desde un marcador o el filtro). */
    fun openCourt(courtId: String) {
        openedCourtId.value = courtId
    }

    fun closeCourt() {
        openedCourtId.value = null
    }
}

/** Qué pasa ahora en una losa con partido. */
enum class CourtActivity {
    /** Hay un partido jugándose (dura [Match.DEFAULT_DURATION_MINUTES]). */
    IN_PLAY,

    /** Un partido empieza dentro de [OCCUPIED_AHEAD_MINUTES] minutos. */
    STARTING_SOON,
}

/** Partido abierto o lleno que se está jugando en [now]. Uno finalizado o cancelado ya no ocupa la losa. */
internal fun Match.isInPlayAt(now: LocalDateTime): Boolean =
    (status == MatchStatus.OPEN || status == MatchStatus.FULL) &&
        !dateTime.isAfter(now) && dateTime.plusMinutes(Match.DEFAULT_DURATION_MINUTES).isAfter(now)

/** Partido abierto o lleno que empieza dentro de la próxima hora. */
internal fun Match.startsSoonAt(now: LocalDateTime): Boolean =
    (status == MatchStatus.OPEN || status == MatchStatus.FULL) &&
        dateTime.isAfter(now) && dateTime.isBefore(now.plusMinutes(OCCUPIED_AHEAD_MINUTES))

/** Losas con partido en juego o por empezar; si tiene las dos cosas, cuenta "en juego". */
internal fun courtActivity(matches: List<Match>, now: LocalDateTime): Map<String, CourtActivity> {
    val inPlay = matches.filter { it.isInPlayAt(now) }.map { it.courtId }.toSet()
    val soon = matches.filter { it.startsSoonAt(now) }.map { it.courtId }.toSet() - inPlay
    return inPlay.associateWith { CourtActivity.IN_PLAY } + soon.associateWith { CourtActivity.STARTING_SOON }
}

/** Losas en juego o que empiezan dentro de la próxima hora (para el selector de Crear partido). */
internal fun occupiedCourtIds(matches: List<Match>, now: LocalDateTime): Set<String> =
    courtActivity(matches, now).keys

/** Emite al instante y luego cada minuto. */
internal fun minuteTicker(): Flow<Unit> = flow {
    while (true) {
        emit(Unit)
        delay(60_000)
    }
}

/** Una losa se marca ocupada desde una hora antes del partido. */
internal const val OCCUPIED_AHEAD_MINUTES = 60L

/**
 * Ordena del más cercano al más lejano; a igual distancia (misma losa) o sin
 * ubicación, por fecha.
 */
internal fun List<MatchItem>.sortedNearestFirst(): List<MatchItem> =
    sortedWith(compareBy<MatchItem, Double?>(nullsLast()) { it.distanceKm }.thenBy { it.dateTime })
