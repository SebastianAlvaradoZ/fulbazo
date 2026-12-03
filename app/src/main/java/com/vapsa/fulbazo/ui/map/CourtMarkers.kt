package com.vapsa.fulbazo.ui.map

import android.content.Context
import com.google.android.gms.maps.model.MapStyleOptions
import com.vapsa.fulbazo.ui.theme.isDarkSurface
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.maps.android.clustering.Cluster
import com.google.maps.android.clustering.ClusterItem
import com.google.maps.android.clustering.ClusterManager
import com.google.maps.android.clustering.view.DefaultClusterRenderer
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapEffect
import com.google.maps.android.compose.MapsComposeExperimentalApi
import com.google.maps.android.compose.clustering.Clustering
import com.google.maps.android.compose.clustering.rememberClusterManager
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.Court
import kotlinx.coroutines.launch

/** Verde de una losa libre y rojo de una ocupada (iguales en modo claro y oscuro: van sobre el mapa). */
val CourtFreeColor = Color(0xFF2E7D32)
val CourtOccupiedColor = Color(0xFFC62828)

/** Ámbar de una losa con un partido que empieza dentro de la próxima hora. */
val CourtSoonColor = Color(0xFFEF8F00)
private val SelectedRingColor = Color(0xFFFF8F00)
private val BallInk = Color(0xFF1B2B1E)

/** Una losa en el mapa, lista para agruparse con las cercanas. */
data class CourtClusterItem(
    val court: Court,
    val occupied: Boolean,
    val matchCount: Int,
    /** Un partido empieza pronto (si no está [occupied]). */
    val startingSoon: Boolean = false,
    val selected: Boolean,
    /** Lo que lee TalkBack y el título del marcador. */
    private val description: String,
) : ClusterItem {
    override fun getPosition(): LatLng = LatLng(court.latitude, court.longitude)
    override fun getTitle(): String = description
    override fun getSnippet(): String? = null
    override fun getZIndex(): Float = if (selected) 2f else if (occupied) 1f else 0f
}

/** Margen (en píxeles) al acercar el mapa a un grupo de losas. */
internal const val COURTS_BOUNDS_PADDING_PX = 120

/** Acerca el mapa hasta que se vean todas las [courts]. */
suspend fun CameraPositionState.animateToCourts(courts: List<Court>) {
    if (courts.isEmpty()) return
    val bounds = LatLngBounds.builder().apply { courts.forEach { include(LatLng(it.latitude, it.longitude)) } }.build()
    animate(CameraUpdateFactory.newLatLngBounds(bounds, COURTS_BOUNDS_PADDING_PX))
}

/**
 * Pines de las losas dentro de un `GoogleMap`: verde libre, rojo ocupada y la elegida
 * con borde naranja. Al alejar se juntan en pelotas blancas con cuántas son; tocar una
 * acerca el mapa hasta separarlas. Lo usan el mapa principal y el selector de Crear partido.
 *
 * Los íconos se dibujan como imágenes (no como vistas de Compose): así no se cae la app
 * si el mapa se cierra mientras todavía está dibujando los pines.
 */
@OptIn(MapsComposeExperimentalApi::class)
@Composable
@GoogleMapComposable
fun CourtClusters(
    courts: List<Court>,
    occupiedCourtIds: Set<String>,
    selectedCourtId: String?,
    cameraPositionState: CameraPositionState,
    onCourtClick: (String) -> Unit,
    matchCountByCourt: Map<String, Int> = emptyMap(),
    /** Losas con un partido por empezar (ámbar). El selector de Crear partido no las usa. */
    soonCourtIds: Set<String> = emptySet(),
    occupiedLabel: String = stringResource(R.string.map_legend_occupied),
) {
    val freeLabel = stringResource(R.string.map_legend_free)
    val soonLabel = stringResource(R.string.map_legend_soon)
    val markerTemplate = stringResource(R.string.map_court_marker_state)
    val items = remember(courts, matchCountByCourt, occupiedCourtIds, soonCourtIds, selectedCourtId, occupiedLabel) {
        courts.map { court ->
            val occupied = court.id in occupiedCourtIds
            val soon = !occupied && court.id in soonCourtIds
            val count = matchCountByCourt[court.id] ?: 0
            val label = when {
                occupied -> occupiedLabel
                soon -> soonLabel
                else -> freeLabel
            }
            CourtClusterItem(
                court = court,
                occupied = occupied,
                matchCount = count,
                startingSoon = soon,
                selected = court.id == selectedCourtId,
                description = String.format(markerTemplate, court.name, label, count),
            )
        }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnCourtClick by rememberUpdatedState(onCourtClick)
    val clusterManager = rememberClusterManager<CourtClusterItem>() ?: return
    var rendererReady by remember(clusterManager) { mutableStateOf(false) }

    MapEffect(clusterManager) { map ->
        clusterManager.renderer = CourtClusterRenderer(context, map, clusterManager)
        // Sin animar al juntar o separar: los pines cambian al instante y el mapa no se traba.
        clusterManager.setAnimation(false)
        rendererReady = true
    }
    LaunchedEffect(clusterManager) {
        clusterManager.setOnClusterClickListener { cluster ->
            // Tocar un grupo acerca el mapa hasta separar sus losas.
            scope.launch { cameraPositionState.animateToCourts(cluster.items.map { it.court }) }
            true
        }
        clusterManager.setOnClusterItemClickListener { item ->
            currentOnCourtClick(item.court.id)
            true // Sin la ventanita del marcador.
        }
    }
    if (rendererReady) Clustering(items = items, clusterManager = clusterManager)
}

/** Dibuja cada losa como un pin con pelota y cada grupo como una pelota blanca con el número. */
private class CourtClusterRenderer(
    context: Context,
    map: GoogleMap,
    manager: ClusterManager<CourtClusterItem>,
) : DefaultClusterRenderer<CourtClusterItem>(context, map, manager) {

    private val density = context.resources.displayMetrics.density
    private val ball = ContextCompat.getDrawable(context, R.drawable.ic_sports_soccer)?.mutate()?.apply {
        setTint(BallInk.toArgb())
    }
    private val icons = mutableMapOf<String, BitmapDescriptor>()

    private fun pinIcon(color: Color, selected: Boolean): BitmapDescriptor =
        icons.getOrPut("pin-${color.value}-$selected") {
            BitmapDescriptorFactory.fromBitmap(drawPin(color, selected))
        }

    private fun clusterIcon(count: Int, color: Color): BitmapDescriptor {
        val label = if (count > 99) "99+" else count.toString()
        return icons.getOrPut("cluster-$label-${color.value}") {
            BitmapDescriptorFactory.fromBitmap(drawCluster(label, color))
        }
    }

    private val CourtClusterItem.color: Color
        get() = when {
            occupied -> CourtOccupiedColor
            startingSoon -> CourtSoonColor
            else -> CourtFreeColor
        }

    /** El borde del grupo toma el color más urgente de sus losas. */
    private fun Cluster<CourtClusterItem>.color(): Color = when {
        items.any { it.occupied } -> CourtOccupiedColor
        items.any { it.startingSoon } -> CourtSoonColor
        else -> CourtFreeColor
    }

    /** Gota con la punta abajo (marca el lugar exacto) y una pelota blanca adentro. */
    private fun drawPin(fill: Color, selected: Boolean): Bitmap {
        val w = (if (selected) 46 else 38) * density
        val h = w * 1.28f
        val stroke = (if (selected) 3.5f else 2.5f) * density
        val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val path = Path().apply {
            arcTo(RectF(stroke / 2, stroke / 2, w - stroke / 2, w - stroke / 2), 150f, 240f, true)
            lineTo(w / 2, h - stroke)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = fill.toArgb()
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = (if (selected) SelectedRingColor else Color.White).toArgb()
        canvas.drawPath(path, paint)
        // Pelota: círculo blanco con el ícono encima.
        val ballSize = w * 0.66f
        val top = w * 0.17f
        paint.style = Paint.Style.FILL
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(w / 2, top + ballSize / 2, ballSize / 2, paint)
        val icon = w * 0.6f
        ball?.setBounds(
            ((w - icon) / 2).toInt(),
            (top + (ballSize - icon) / 2).toInt(),
            ((w + icon) / 2).toInt(),
            (top + (ballSize + icon) / 2).toInt(),
        )
        ball?.draw(canvas)
        return bitmap
    }

    /** Pelota blanca con borde (rojo si alguna losa está ocupada) y cuántas losas son. */
    private fun drawCluster(label: String, ring: Color): Bitmap {
        val size = (if (label.length >= 2) 52 else 46) * density
        val stroke = 3 * density
        val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(size / 2, size / 2, size / 2 - stroke / 2, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = ring.toArgb()
        canvas.drawCircle(size / 2, size / 2, size / 2 - stroke / 2, paint)
        val icon = 16 * density
        ball?.setBounds(
            ((size - icon) / 2).toInt(),
            (size * 0.14f).toInt(),
            ((size + icon) / 2).toInt(),
            (size * 0.14f + icon).toInt(),
        )
        ball?.draw(canvas)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BallInk.toArgb()
            textSize = 13 * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(label, size / 2, size * 0.14f + icon + text.textSize * 0.95f, text)
        return bitmap
    }

    override fun onBeforeClusterItemRendered(item: CourtClusterItem, markerOptions: MarkerOptions) {
        markerOptions.icon(pinIcon(item.color, item.selected))
            .anchor(0.5f, 1f)
            .title(item.title)
            .zIndex(item.zIndex)
    }

    override fun onClusterItemUpdated(item: CourtClusterItem, marker: Marker) {
        marker.setIcon(pinIcon(item.color, item.selected))
        marker.setAnchor(0.5f, 1f)
        marker.title = item.title
        marker.zIndex = item.zIndex
    }

    override fun onBeforeClusterRendered(cluster: Cluster<CourtClusterItem>, markerOptions: MarkerOptions) {
        markerOptions.icon(clusterIcon(cluster.size, cluster.color())).anchor(0.5f, 0.5f)
    }

    override fun onClusterUpdated(cluster: Cluster<CourtClusterItem>, marker: Marker) {
        marker.setIcon(clusterIcon(cluster.size, cluster.color()))
        marker.setAnchor(0.5f, 0.5f)
    }
}

/** Leyenda del mapa: qué significa cada color. */
@Composable
fun CourtLegend(modifier: Modifier = Modifier, showInPlayAndSoon: Boolean = false) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendItem(CourtFreeColor, stringResource(R.string.map_legend_free))
            if (showInPlayAndSoon) {
                // Mapa principal: rojo = se está jugando, ámbar = empieza en menos de una hora.
                LegendItem(CourtSoonColor, stringResource(R.string.map_legend_soon))
                LegendItem(CourtOccupiedColor, stringResource(R.string.map_legend_in_play))
            } else {
                LegendItem(CourtOccupiedColor, stringResource(R.string.map_legend_occupied))
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/** Estilo oscuro del mapa (verde casi negro) cuando la app está en modo oscuro. */
@Composable
fun rememberCourtMapStyle(): MapStyleOptions? {
    val context = LocalContext.current
    val dark = isDarkSurface()
    return remember(dark) { if (dark) MapStyleOptions.loadRawResourceStyle(context, R.raw.map_dark) else null }
}
