package com.vapsa.fulbazo.ui.map

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.Court
import com.vapsa.fulbazo.ui.match.create.matchesQuery

private val FieldShape = RoundedCornerShape(16.dp)

/** Menú desplegable "Distrito": Todos y los distritos en orden alfabético. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DistrictDropdown(
    districts: List<String>,
    selected: String?,
    onSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val allLabel = stringResource(R.string.map_filter_all_districts)
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = selected ?: allLabel,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.map_filter_district_label)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_map), null, Modifier.size(20.dp)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = FieldShape,
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MenuOption(allLabel, selected == null) {
                onSelected(null)
                expanded = false
            }
            districts.forEach { district ->
                MenuOption(district, selected == district) {
                    onSelected(district)
                    expanded = false
                }
            }
        }
    }
}

/**
 * Menú desplegable "Losa": Todas y las losas del distrito elegido. Se puede escribir en
 * el campo para buscar (sin importar tildes), útil cuando hay muchas losas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CourtDropdown(
    courts: List<Court>,
    matchCountByCourt: Map<String, Int>,
    selectedCourtId: String?,
    onSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    // null mientras no se escribe: el campo muestra la losa elegida.
    var query by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val allLabel = stringResource(R.string.map_filter_all)
    val selectedCourt = courts.firstOrNull { it.id == selectedCourtId }
    val shown = query?.let { q -> courts.filter { it.matchesQuery(q) } } ?: courts

    fun choose(courtId: String?) {
        onSelected(courtId)
        expanded = false
        query = null
        focusManager.clearFocus()
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { open ->
            expanded = open
            if (!open) query = null
        },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = query ?: selectedCourt?.name ?: allLabel,
            onValueChange = {
                query = it
                expanded = true
            },
            singleLine = true,
            label = { Text(stringResource(R.string.map_filter_court_label)) },
            placeholder = { Text(stringResource(R.string.map_filter_court_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_place), null, Modifier.size(20.dp)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = FieldShape,
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                .fillMaxWidth()
                // Al tocar el campo se vacía para escribir; al salir vuelve a la losa elegida.
                .onFocusChanged { focus ->
                    if (focus.isFocused && query == null) query = ""
                    if (!focus.isFocused) query = null
                },
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { choose(selectedCourtId) }) {
            if (query.isNullOrBlank()) {
                MenuOption(allLabel, selectedCourtId == null) { choose(null) }
            }
            shown.forEach { court ->
                MenuOption(
                    stringResource(R.string.map_filter_court, court.name, matchCountByCourt[court.id] ?: 0),
                    court.id == selectedCourtId,
                ) { choose(court.id) }
            }
            if (shown.isEmpty()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.map_filter_no_results)) },
                    onClick = {},
                    enabled = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuOption(text: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.Bold else null,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        },
        onClick = onClick,
        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
    )
}
