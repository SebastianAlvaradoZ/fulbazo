package com.vapsa.fulbazo.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vapsa.fulbazo.ui.theme.isDarkSurface

/**
 * Hoja inferior de la app: esquinas de 28 dp, asa para arrastrar bien visible y
 * fondo acorde al tema (casi negro en oscuro).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FulbazoBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge.copy(
            bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp),
            bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp),
        ),
        containerColor = if (isDarkSurface()) scheme.surfaceContainerLow else scheme.surfaceContainerLowest,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                width = 40.dp,
                height = 5.dp,
                color = scheme.onSurfaceVariant.copy(alpha = 0.45f),
            )
        },
        content = content,
    )
}
