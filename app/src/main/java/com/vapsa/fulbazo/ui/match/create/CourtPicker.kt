package com.vapsa.fulbazo.ui.match.create

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import com.vapsa.fulbazo.R
import com.google.maps.android.compose.MapProperties
import com.vapsa.fulbazo.ui.map.rememberCourtMapStyle
import com.vapsa.fulbazo.ui.components.BackButton
import com.vapsa.fulbazo.domain.model.Court
import com.vapsa.fulbazo.domain.model.GeoPoint
import com.vapsa.fulbazo.domain.model.Match
import com.vapsa.fulbazo.ui.map.CourtClusters
import com.vapsa.fulbazo.ui.map.CourtFreeColor
import com.vapsa.fulbazo.ui.map.CourtLegend
import com.vapsa.fulbazo.ui.map.CourtOccupiedColor
import com.vapsa.fulbazo.ui.map.animateToCourts
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.ui.res.pluralStringResource

/** Zoom con el que se ve todo Arequipa en el selector. */
private const val PICKER_CITY_ZOOM = 11.8f

const val COURT_PICKER_LIST_TAG = "court_picker_list"
const val COURT_PICKER_SEARCH_TAG = "court_picker_search"

/**
 * Campo "Losa" de Crear partido: muestra la elegida y, al tocarlo, abre el selector.
 */
@Composable
fun CourtPickerField(
    selected: Court?,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    Box(modifier) {
        OutlinedTextField(
            value = selected?.let { "${it.name} · ${it.district}" }.orEmpty(),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = { Text(label) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_place), contentDescription = null) },
            trailingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        // Capa encima del campo: tocar en cualquier parte abre el selector.
        Box(
            Modifier
                .matchParentSize()
                .padding(top = 8.dp)
                .clickable(enabled = enabled, onClick = onClick),
        )
    }
}

/**
 * Selector de losa a pantalla completa: búsqueda, filtro por distrito, mapa con los
 * mismos pines del mapa principal (en rojo las que chocan con la fecha y hora elegidas)
 * y la lista de resultados. El mapa se puede ampliar a toda la pantalla.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourtPickerDialog(
    uiState: CreateMatchUiState,
    mapsAvailable: Boolean,
    onQueryChange: (String) -> Unit,
    onDistrictChange: (String?) -> Unit,
    onCourtChosen: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var previewCourtId by rememberSaveable { mutableStateOf(uiState.courtId) }
    var fullscreenMap by rememberSaveable { mutableStateOf(false) }
    val preview = uiState.courts.firstOrNull { it.id == previewCourtId }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Con el mapa ampliado, "atrás" vuelve a la lista en vez de cerrar.
        BackHandler(enabled = fullscreenMap) { fullscreenMap = false }
        Scaffold(
            topBar = {
                if (!fullscreenMap) {
                    TopAppBar(
                        title = { Text(stringResource(R.string.court_picker_title)) },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_close))
                            }
                        },
                    )
                }
            },
        ) { innerPadding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (!fullscreenMap) {
                    PickerFilters(uiState, onQueryChange, onDistrictChange, Modifier.padding(horizontal = 16.dp))
                }
                if (mapsAvailable) {
                    Box(
                        if (fullscreenMap) Modifier.weight(1f) else Modifier.fillMaxWidth().height(230.dp),
                    ) {
                        PickerMap(
                            courts = uiState.pickerCourts,
                            busyCourtIds = uiState.busyCourtIds,
                            selectedCourtId = previewCourtId,
                            district = uiState.courtDistrict,
                            onCourtClick = { previewCourtId = it },
                        )
                        if (fullscreenMap) {
                            // Búsqueda y distritos flotando sobre el mapa ampliado.
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                shadowElevation = 4.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    BackButton(onClick = { fullscreenMap = false }, modifier = Modifier.padding(top = 8.dp))
                                    PickerFilters(
                                        uiState,
                                        onQueryChange,
                                        onDistrictChange,
                                        Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp),
                                    )
                                }
                            }
                        } else {
                            CourtLegend(
                                Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp),
                            )
                        }
                        Surface(
                            onClick = { fullscreenMap = !fullscreenMap },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .align(if (fullscreenMap) Alignment.BottomEnd else Alignment.TopEnd)
                                .padding(10.dp)
                                .padding(bottom = if (fullscreenMap && preview != null) 170.dp else 0.dp)
                                .size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(if (fullscreenMap) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen),
                                    contentDescription = stringResource(
                                        if (fullscreenMap) R.string.court_picker_map_exit else R.string.court_picker_map_full,
                                    ),
                                )
                            }
                        }
                        if (fullscreenMap && preview != null) {
                            CourtPreviewCard(
                                court = preview,
                                conflict = uiState.startDateTime?.let { findCourtConflict(uiState.matches, preview.id, it) },
                                busyNow = uiState.startDateTime == null && preview.id in uiState.busyCourtIds,
                                onChoose = { onCourtChosen(preview.id) },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(12.dp),
                            )
                        }
                    }
                }
                if (!fullscreenMap) {
                    if (preview != null && mapsAvailable) {
                        CourtPreviewCard(
                            court = preview,
                            conflict = uiState.startDateTime?.let { findCourtConflict(uiState.matches, preview.id, it) },
                            busyNow = uiState.startDateTime == null && preview.id in uiState.busyCourtIds,
                            onChoose = { onCourtChosen(preview.id) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    PickerResults(
                        uiState = uiState,
                        onCourtChosen = onCourtChosen,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerFilters(
    uiState: CreateMatchUiState,
    onQueryChange: (String) -> Unit,
    onDistrictChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextField(
            value = uiState.courtQuery,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.court_picker_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = if (uiState.courtQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.court_picker_clear))
                    }
                }
            } else {
                null
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(COURT_PICKER_SEARCH_TAG),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = uiState.courtDistrict == null,
                    onClick = { onDistrictChange(null) },
                    label = { Text(stringResource(R.string.map_filter_all_districts)) },
                )
            }
            items(uiState.districts, key = { it }) { district ->
                FilterChip(
                    selected = uiState.courtDistrict == district,
                    onClick = { onDistrictChange(district) },
                    label = { Text(district) },
                )
            }
        }
    }
}

@Composable
private fun PickerMap(
    courts: List<Court>,
    busyCourtIds: Set<String>,
    selectedCourtId: String?,
    district: String?,
    onCourtClick: (String) -> Unit,
) {
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(GeoPoint.AREQUIPA.latitude, GeoPoint.AREQUIPA.longitude), PICKER_CITY_ZOOM)
    }
    var mapLoaded by remember { mutableStateOf(false) }
    // Al cambiar el distrito o la búsqueda, el mapa se acerca a los resultados.
    LaunchedEffect(district, courts.size, mapLoaded) {
        if (!mapLoaded) return@LaunchedEffect
        if (district != null || courts.size in 1..10) {
            cameraPositionState.animateToCourts(courts)
        } else {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(LatLng(GeoPoint.AREQUIPA.latitude, GeoPoint.AREQUIPA.longitude), PICKER_CITY_ZOOM),
            )
        }
    }
    val description = stringResource(R.string.court_picker_map_description)
    GoogleMap(
        modifier = Modifier
            .fillMaxSize()
            .semantics { contentDescription = description },
        cameraPositionState = cameraPositionState,
        properties = MapProperties(mapStyleOptions = rememberCourtMapStyle()),
        uiSettings = MapUiSettings(mapToolbarEnabled = false, zoomControlsEnabled = false, myLocationButtonEnabled = false),
        onMapLoaded = { mapLoaded = true },
    ) {
        CourtClusters(
            courts = courts,
            occupiedCourtIds = busyCourtIds,
            selectedCourtId = selectedCourtId,
            cameraPositionState = cameraPositionState,
            onCourtClick = onCourtClick,
        )
    }
}

/** Tarjeta de la losa tocada en el mapa, con el botón para elegirla. */
@Composable
private fun CourtPreviewCard(
    court: Court,
    conflict: Match?,
    busyNow: Boolean,
    onChoose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        tonalElevation = 2.dp,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(court.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                listOf(court.district, court.address).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(if (court.hasLighting) R.string.court_lighting_yes else R.string.court_lighting_no),
                style = MaterialTheme.typography.labelMedium,
            )
            when {
                conflict != null -> Text(
                    courtBusyMessage(conflict),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                busyNow -> Text(
                    stringResource(R.string.court_picker_busy_now),
                    style = MaterialTheme.typography.labelMedium,
                    color = CourtOccupiedColor,
                )
            }
            Button(onClick = onChoose, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.court_picker_choose))
            }
        }
    }
}

@Composable
private fun PickerResults(
    uiState: CreateMatchUiState,
    onCourtChosen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val courts = uiState.pickerCourts
    if (courts.isEmpty()) {
        Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                stringResource(R.string.court_picker_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(
        modifier = modifier.testTag(COURT_PICKER_LIST_TAG),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Text(
                pluralStringResource(R.plurals.court_picker_count, courts.size, courts.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        items(courts, key = { it.id }) { court ->
            val busy = court.id in uiState.busyCourtIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCourtChosen(court.id) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(if (busy) CourtOccupiedColor else CourtFreeColor, CircleShape),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        court.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (court.id == uiState.courtId) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf(court.district, court.address).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    stringResource(if (busy) R.string.map_legend_occupied else R.string.map_legend_free),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (busy) CourtOccupiedColor else CourtFreeColor,
                )
            }
            HorizontalDivider(Modifier.padding(start = 40.dp))
        }
    }
}

private val TimeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-PE"))

private fun LocalTime.short(): String = format(TimeFormat).replace(" ", " ")

/** "Esta losa ya tiene un partido de 7:00 p. m. a 8:30 p. m." */
@Composable
fun courtBusyMessage(conflict: Match): String = stringResource(
    R.string.create_match_error_court_busy,
    conflict.dateTime.toLocalTime().short(),
    conflict.dateTime.plusMinutes(Match.DEFAULT_DURATION_MINUTES).toLocalTime().short(),
)
