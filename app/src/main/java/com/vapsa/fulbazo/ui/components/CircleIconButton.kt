package com.vapsa.fulbazo.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vapsa.fulbazo.R

/**
 * Botón circular con borde fino para acciones de la barra superior (volver, buscar,
 * mensajes…). [onBrand] lo adapta a fondos verdes: blanco translúcido.
 */
@Composable
fun CircleIconButton(
    painter: Painter,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onBrand: Boolean = false,
    enabled: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (onBrand) Color.White.copy(alpha = 0.16f) else scheme.surfaceContainerHigh.copy(alpha = 0.7f)
    val borderColor = if (onBrand) Color.White.copy(alpha = 0.28f) else scheme.outlineVariant.copy(alpha = 0.8f)
    val iconColor = if (onBrand) Color.White else scheme.onSurface
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .size(44.dp)
            .border(1.dp, borderColor, CircleShape),
        colors = IconButtonDefaults.iconButtonColors(containerColor = container, contentColor = iconColor),
    ) {
        if (content != null) content() else Icon(painter, contentDescription, Modifier.size(22.dp))
    }
}

/** Botón "Volver" de las pantallas internas. */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier, onBrand: Boolean = false) {
    CircleIconButton(
        painter = painterResource(R.drawable.ic_arrow_back),
        contentDescription = stringResource(R.string.action_back),
        onClick = onClick,
        // Un poco de aire respecto al borde de la pantalla.
        modifier = modifier.padding(start = 8.dp),
        onBrand = onBrand,
    )
}
