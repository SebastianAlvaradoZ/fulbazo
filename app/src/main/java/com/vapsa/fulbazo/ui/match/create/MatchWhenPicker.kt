package com.vapsa.fulbazo.ui.match.create

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.Match
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private val ChipShape = RoundedCornerShape(16.dp)
private const val HOURS_PER_ROW = 4

/**
 * Sección "¿Cuándo?" de Crear partido: un resumen legible del horario, atajos de días
 * (hoy, mañana y la semana) y una grilla de horas que marca las que ya pasaron y las
 * que chocan con otro partido en la losa elegida. "Otra fecha" y "Otra hora" abren los
 * selectores de Material 3 para casos fuera de los atajos.
 */
@Composable
internal fun MatchWhenPicker(
    uiState: CreateMatchUiState,
    onDateChange: (LocalDate) -> Unit,
    onTimeChange: (LocalTime) -> Unit,
    enabled: Boolean,
    maxDate: LocalDate,
    pastError: String?,
) {
    var datePickerOpen by rememberSaveable { mutableStateOf(false) }
    var timePickerOpen by rememberSaveable { mutableStateOf(false) }
    val today = uiState.now.toLocalDate()

    ScheduleSummary(uiState)

    Text(stringResource(R.string.create_match_when_day), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        uiState.quickDays.forEach { day ->
            val top = when (day) {
                today -> stringResource(R.string.create_match_today)
                today.plusDays(1) -> stringResource(R.string.create_match_tomorrow)
                else -> shortWeekday(day)
            }
            ScheduleChip(
                selected = uiState.date == day,
                onClick = { onDateChange(day) },
                enabled = enabled,
                modifier = Modifier.width(68.dp),
            ) {
                Text(top, style = MaterialTheme.typography.labelMedium)
                Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        val otherDate = uiState.date?.takeIf { it !in uiState.quickDays }
        ScheduleChip(
            selected = otherDate != null,
            onClick = { datePickerOpen = true },
            enabled = enabled,
            modifier = Modifier.width(92.dp),
        ) {
            Icon(painterResource(R.drawable.ic_calendar), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text = otherDate?.let(::shortDate) ?: stringResource(R.string.create_match_other_date),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }

    Text(stringResource(R.string.create_match_when_time), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        QUICK_TIMES.chunked(HOURS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { time -> HourChip(uiState, time, enabled, onTimeChange, Modifier.weight(1f)) }
            }
        }
        val otherTime = uiState.time?.takeIf { it !in QUICK_TIMES }
        ScheduleChip(
            selected = otherTime != null,
            onClick = { timePickerOpen = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            horizontal = true,
        ) {
            Icon(painterResource(R.drawable.ic_schedule), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = otherTime?.let { stringResource(R.string.create_match_other_time_value, hourText(it)) }
                    ?: stringResource(R.string.create_match_other_time),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }

    if (QUICK_TIMES.any { uiState.timeStatus(it) == TimeSlotStatus.BUSY }) {
        Text(
            stringResource(R.string.create_match_busy_legend),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    pastError?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }

    if (datePickerOpen) {
        MatchDatePickerDialog(
            initial = uiState.date ?: today,
            minDate = today,
            maxDate = maxDate,
            onConfirm = {
                onDateChange(it)
                datePickerOpen = false
            },
            onDismiss = { datePickerOpen = false },
        )
    }
    if (timePickerOpen) {
        MatchTimePickerDialog(
            initial = uiState.time ?: LocalTime.of(18, 0),
            onConfirm = {
                onTimeChange(it)
                timePickerOpen = false
            },
            onDismiss = { timePickerOpen = false },
        )
    }
}

/** "Viernes 5 de diciembre, 19:00 – 20:30" y la duración del partido. */
@Composable
private fun ScheduleSummary(uiState: CreateMatchUiState) {
    val colors = MaterialTheme.colorScheme
    val start = uiState.startDateTime
    val problem = uiState.isInPast || uiState.courtConflict != null
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (problem) colors.errorContainer else colors.primaryContainer,
        contentColor = if (problem) colors.onErrorContainer else colors.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_calendar), contentDescription = null, modifier = Modifier.size(28.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = start?.let {
                        stringResource(R.string.create_match_summary, longDate(it.toLocalDate()), hourText(it.toLocalTime()), hourText(matchEnd(it).toLocalTime()))
                    } ?: stringResource(R.string.create_match_summary_empty),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(R.string.create_match_duration, Match.DEFAULT_DURATION_MINUTES.toInt()),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun HourChip(
    uiState: CreateMatchUiState,
    time: LocalTime,
    enabled: Boolean,
    onTimeChange: (LocalTime) -> Unit,
    modifier: Modifier,
) {
    val status = uiState.timeStatus(time)
    val stateText = when (status) {
        TimeSlotStatus.BUSY -> stringResource(R.string.create_match_slot_busy)
        TimeSlotStatus.PAST -> stringResource(R.string.create_match_slot_past)
        TimeSlotStatus.AVAILABLE -> null
    }
    ScheduleChip(
        selected = uiState.time == time,
        onClick = { onTimeChange(time) },
        enabled = enabled && status == TimeSlotStatus.AVAILABLE,
        status = status,
        modifier = modifier
            .height(44.dp)
            .semantics { if (stateText != null) stateDescription = stateText },
        horizontal = true,
    ) {
        Text(
            hourText(time),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textDecoration = if (status == TimeSlotStatus.AVAILABLE) null else TextDecoration.LineThrough,
        )
    }
}

/** Chip redondeado: verde si está elegido, rojo si la losa está ocupada y apagado si ya pasó. */
@Composable
private fun ScheduleChip(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    status: TimeSlotStatus = TimeSlotStatus.AVAILABLE,
    horizontal: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container = when {
        status == TimeSlotStatus.BUSY -> colors.errorContainer.copy(alpha = 0.55f)
        status == TimeSlotStatus.PAST -> colors.surfaceVariant.copy(alpha = 0.35f)
        selected -> colors.primary
        else -> colors.surfaceContainerHigh
    }
    val contentColor = when {
        status == TimeSlotStatus.BUSY -> colors.error
        status == TimeSlotStatus.PAST -> colors.onSurfaceVariant.copy(alpha = 0.5f)
        selected -> colors.onPrimary
        else -> colors.onSurface
    }
    Surface(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = ChipShape,
        color = container,
        contentColor = contentColor,
        border = if (selected || status != TimeSlotStatus.AVAILABLE) null else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        if (horizontal) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) { content() }
        } else {
            Column(
                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) { content() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchDatePickerDialog(
    initial: LocalDate,
    minDate: LocalDate,
    maxDate: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val minMillis = minDate.toUtcMillis()
    val maxMillis = maxDate.toUtcMillis()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toUtcMillis(),
        initialDisplayedMonthMillis = initial.toUtcMillis(),
        yearRange = minDate.year..maxDate.year,
        // Solo fechas desde hoy hasta el límite.
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in minMillis..maxMillis
            override fun isSelectableYear(year: Int) = year in minDate.year..maxDate.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onConfirm(it.toUtcLocalDate()) } },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.dialog_accept)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    ) {
        DatePicker(
            state = state,
            title = { Text(stringResource(R.string.create_match_choose_date), Modifier.padding(start = 24.dp, top = 16.dp)) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchTimePickerDialog(
    initial: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_match_choose_time)) },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text(stringResource(R.string.dialog_accept))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
        text = { TimePicker(state = state) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

// El DatePicker trabaja con milisegundos en UTC.
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
