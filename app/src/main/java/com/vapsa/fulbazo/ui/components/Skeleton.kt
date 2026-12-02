package com.vapsa.fulbazo.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.ui.theme.Spacing

/**
 * Efecto "shimmer": un brillo que recorre la forma de izquierda a derecha mientras
 * el contenido carga. Usa los colores del tema, así se ve bien en claro y oscuro.
 * La animación se lee al dibujar, sin recomponer la pantalla en cada cuadro.
 */
fun Modifier.shimmer(shape: Shape = RoundedCornerShape(8.dp)): Modifier = composed {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val base = onSurface.copy(alpha = 0.08f)
    val highlight = onSurface.copy(alpha = 0.16f)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerProgress",
    )
    clip(shape).drawBehind {
        val width = size.width
        val start = -width + 2 * width * progress
        drawRect(
            Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = Offset(start, 0f),
                end = Offset(start + width, size.height),
            ),
        )
    }
}

/** Bloque gris con brillo, del tamaño que se le dé. */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(8.dp)) {
    Box(modifier.shimmer(shape))
}

/** Una línea de texto de mentira: [fraction] del ancho disponible. */
@Composable
fun SkeletonLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 14.dp) {
    SkeletonBox(modifier.fillMaxWidth(fraction).height(height), RoundedCornerShape(height / 2))
}

/** Forma de cada pantalla mientras carga. */
enum class SkeletonLayout {
    /** Tarjetas de partido (mapa, mis partidos, invitaciones, losa). */
    CARDS,

    /** Filas de jugadores (amigos, búsqueda, grupos, calificar). */
    ROWS,

    /** Cabecera de perfil con puntajes. */
    PROFILE,

    /** Detalle de un partido: tarjeta y grilla de jugadores. */
    DETAIL,

    /** Formularios (crear partido, editar perfil, mis estadísticas). */
    FORM,
}

/**
 * Esqueleto con la forma del contenido real. Para TalkBack es un solo elemento
 * que dice "Cargando".
 */
@Composable
fun SkeletonContent(layout: SkeletonLayout, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.loading)
    Column(
        modifier = modifier
            .clearAndSetSemantics { contentDescription = description }
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        when (layout) {
            SkeletonLayout.CARDS -> repeat(3) { MatchCardSkeleton() }
            SkeletonLayout.ROWS -> repeat(5) { PlayerRowSkeleton() }
            SkeletonLayout.PROFILE -> ProfileSkeleton()
            SkeletonLayout.DETAIL -> DetailSkeleton()
            SkeletonLayout.FORM -> FormSkeleton()
        }
    }
}

/** Igual que la tarjeta de partido: bloque de fecha, losa, chips y barra de cupos. */
@Composable
fun MatchCardSkeleton(modifier: Modifier = Modifier) {
    FulbazoCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                SkeletonBox(Modifier.size(width = 56.dp, height = 72.dp), RoundedCornerShape(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SkeletonLine(0.8f, height = 18.dp)
                    SkeletonLine(0.45f)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        repeat(3) { SkeletonBox(Modifier.size(width = 56.dp, height = 24.dp), CircleShape) }
                    }
                }
            }
            SkeletonLine(0.35f, height = 12.dp)
            SkeletonLine(1f, height = 6.dp)
        }
    }
}

/** Igual que una fila de jugador: avatar y dos líneas. */
@Composable
fun PlayerRowSkeleton(modifier: Modifier = Modifier) {
    FulbazoCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SkeletonBox(Modifier.size(48.dp), CircleShape)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SkeletonLine(0.5f, height = 16.dp)
                SkeletonLine(0.7f, height = 12.dp)
            }
        }
    }
}

/** Portada, avatar, apodo, etiquetas y anillos de puntaje. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileSkeleton() {
    Box {
        SkeletonBox(Modifier.fillMaxWidth().height(120.dp), RoundedCornerShape(20.dp))
        SkeletonBox(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 48.dp)
                .size(96.dp),
            CircleShape,
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        SkeletonLine(0.4f, height = 22.dp)
        SkeletonLine(0.55f)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            repeat(3) { SkeletonBox(Modifier.size(width = 84.dp, height = 32.dp), CircleShape) }
        }
    }
    FulbazoCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            repeat(2) { SkeletonBox(Modifier.size(64.dp), CircleShape) }
        }
    }
    repeat(3) { SkeletonLine(1f, height = 12.dp) }
}

/** Tarjeta del partido y la grilla de jugadores. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailSkeleton() {
    MatchCardSkeleton()
    SkeletonLine(0.4f, height = 18.dp)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        repeat(8) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBox(Modifier.size(56.dp), CircleShape)
                SkeletonBox(Modifier.width(48.dp).height(10.dp), CircleShape)
            }
        }
    }
}

/** Campos de un formulario. */
@Composable
private fun FormSkeleton() {
    SkeletonBox(Modifier.fillMaxWidth().height(96.dp), RoundedCornerShape(20.dp))
    repeat(5) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonLine(0.3f, height = 12.dp)
            SkeletonBox(Modifier.fillMaxWidth().height(56.dp), RoundedCornerShape(12.dp))
        }
    }
}

/** Líneas de texto (por ejemplo, el resumen de la IA mientras se genera). */
@Composable
fun SkeletonParagraph(lines: Int = 3, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        repeat(lines) { index -> SkeletonLine(if (index == lines - 1) 0.6f else 1f, height = 12.dp) }
    }
}
