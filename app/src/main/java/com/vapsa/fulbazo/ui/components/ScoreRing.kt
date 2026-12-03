package com.vapsa.fulbazo.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.ui.theme.glow
import com.vapsa.fulbazo.ui.theme.isDarkSurface
import com.vapsa.fulbazo.domain.model.SkillScale

/**
 * Puntaje dentro de un anillo que se llena según la escala de 1 a 5: así se ve
 * de un vistazo si 3.7 es mucho o poco. El anillo se llena con una animación.
 */
@Composable
fun ScoreRing(
    value: Double,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    progressColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) (value / SkillScale.MAX).toFloat().coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 800),
        label = "scoreRing",
    )
    // Halo suave del color del puntaje, más marcado en el tema oscuro.
    val glowAlpha = if (isDarkSurface()) 0.35f else 0.12f
    Box(
        modifier
            .size(size)
            .glow(progressColor, radius = size / 5, cornerRadius = size / 2, alpha = glowAlpha * progress),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.size(size),
            color = progressColor,
            trackColor = trackColor,
            strokeWidth = (size / 10).coerceAtLeast(4.dp),
            strokeCap = StrokeCap.Round,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.stats_overall_value, value),
                style = if (size >= 64.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = progressColor,
            )
            Text(
                stringResource(R.string.score_out_of, SkillScale.MAX),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
