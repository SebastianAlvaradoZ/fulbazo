package com.vapsa.fulbazo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.vapsa.fulbazo.ui.theme.isDarkSurface

/**
 * Tarjeta de la app, con esquinas de 24 dp. En claro es blanca con sombra suave y
 * un borde finito; en oscuro es casi negra con un filo verde tenue arriba, como en
 * las apps "outdoor".
 */
@Composable
fun FulbazoCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkSurface()
    val colors = CardDefaults.cardColors(
        containerColor = if (dark) scheme.surfaceContainer else scheme.surfaceContainerLowest,
        contentColor = scheme.onSurface,
    )
    val elevation = if (dark) {
        CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    } else {
        CardDefaults.cardElevation(defaultElevation = 2.dp, pressedElevation = 6.dp)
    }
    val border = cardBorder()
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = shape, colors = colors, elevation = elevation, border = border, content = content)
    } else {
        Card(modifier = modifier, shape = shape, colors = colors, elevation = elevation, border = border, content = content)
    }
}

/** Borde de 1 dp: en oscuro, verde que se desvanece hacia abajo; en claro, gris muy suave. */
@Composable
fun cardBorder(): BorderStroke {
    val scheme = MaterialTheme.colorScheme
    return if (isDarkSurface()) {
        BorderStroke(1.dp, Brush.verticalGradient(listOf(scheme.primary.copy(alpha = 0.35f), scheme.outlineVariant.copy(alpha = 0.4f), Color.Transparent)))
    } else {
        BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f))
    }
}
