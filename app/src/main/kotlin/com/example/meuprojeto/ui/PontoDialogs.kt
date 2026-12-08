package com.example.meuprojeto.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.Holiday
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme
import com.example.meuprojeto.ui.theme.tabular
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

internal enum class TimeField(val label: String, val icon: ImageVector) {
    ENTRADA("Entrada", PontoIcons.LogIn),
    ALMOCO_INICIO("Início Almoço", PontoIcons.Coffee),
    ALMOCO_FIM("Fim Almoço", PontoIcons.Coffee),
    SAIDA("Saída", PontoIcons.LogOut)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DayEditorSheet(
    date: LocalDate,
    initialRecord: DayRecord,
    autoHoliday: Holiday?,
    isVacationDay: Boolean,
    defaults: DefaultTimes,
    onDismiss: () -> Unit,
    onSave: (DayRecord) -> Unit,
    onMoveHoliday: (fromDate: LocalDate, toDate: LocalDate, holidayName: String) -> Unit = { _, _, _ -> }
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = PontoTheme.colors
    val haptic = LocalHapticFeedback.current

    var entrada by remember(initialRecord) { mutableStateOf(initialRecord.entrada) }
    var almocoInicio by remember(initialRecord) { mutableStateOf(initialRecord.almocoInicio) }
    var almocoFim by remember(initialRecord) { mutableStateOf(initialRecord.almocoFim) }
    var saida by remember(initialRecord) { mutableStateOf(initialRecord.saida) }
    var observacao by remember(initialRecord) { mutableStateOf(initialRecord.observacao) }
    var ignoreAutoHoliday by remember(initialRecord) { mutableStateOf(initialRecord.ignoreAutoHoliday) }
    var dayType by remember(initialRecord) {
        mutableStateOf(TimeUtils.effectiveDayType(initialRecord, autoHoliday, isVacationDay))
    }
    var activePickerField by remember { mutableStateOf<TimeField?>(null) }
    var pickingMoveHolidayDate by remember { mutableStateOf(false) }

    val draftRecord = DayRecord(
        day = initialRecord.day,
        entrada = entrada,
        almocoInicio = almocoInicio,
        almocoFim = almocoFim,
        saida = saida,
        observacao = observacao,
        type = dayType,
        ignoreAutoHoliday = ignoreAutoHoliday
    )
    val rawTotal = TimeUtils.rawTotalDay(draftRecord)
    val exceedsTenHours = rawTotal != null && rawTotal > TimeUtils.MAX_DAILY_DURATION
    val isNegativeDuration = rawTotal != null && rawTotal.isNegative
    val dailyTarget = TimeUtils.expectedDailyDuration(defaults)
    val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val requirement = if (isWeekend || dayType != DayType.NORMAL) Duration.ZERO else dailyTarget
    val liveDelta = rawTotal?.takeIf { !it.isNegative && !exceedsTenHours }?.minus(requirement)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = PontoDimens.RadiusXl, topEnd = PontoDimens.RadiusXl)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = PontoDimens.SpaceXl)
                .padding(bottom = PontoDimens.Space2xl),
            verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceLg)
        ) {
            // Sheet Header with live calculated Total + Bank Delta
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            autoHoliday != null && !ignoreAutoHoliday -> "Feriado · ${autoHoliday.name}"
                            autoHoliday != null && ignoreAutoHoliday -> "Feriado automático removido · ${autoHoliday.name}"
                            else -> "Editar registro"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = date.format(editorDateFormatter).capitalizePt(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (rawTotal != null && !isNegativeDuration) {
                    Column(horizontalAlignment = Alignment.End) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (exceedsTenHours) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                extended.successContainer
                            }
                        ) {
                            Text(
                                text = TimeUtils.formatDuration(rawTotal),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = if (exceedsTenHours) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    extended.onSuccessContainer
                                }
                            )
                        }
                        if (liveDelta != null && !liveDelta.isZero) {
                            Text(
                                text = "Banco ${TimeUtils.formatSignedDuration(liveDelta)}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = if (liveDelta.isNegative) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    extended.success
                                }
                            )
                        }
                    }
                }
            }

            // Day Type Selector (Normal / Feriado / Folga / Atestado / Férias)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Classificação do dia",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DayType.entries.forEach { type ->
                        val selected = dayType == type
                        FilterChip(
                            selected = selected,
                            onClick = {
                                dayType = type
                                if (type == DayType.NORMAL && autoHoliday != null) {
                                    ignoreAutoHoliday = true
                                    val obsTrim = observacao.trim()
                                    if (obsTrim.equals(autoHoliday.name, ignoreCase = true) ||
                                        obsTrim.equals("Feriado", ignoreCase = true)
                                    ) {
                                        observacao = ""
                                    }
                                } else if (type == DayType.FERIADO) {
                                    ignoreAutoHoliday = false
                                    if (observacao.isBlank()) {
                                        observacao = autoHoliday?.name ?: "Feriado"
                                    }
                                } else if (type == DayType.ATESTADO && observacao.isBlank()) {
                                    observacao = "Atestado"
                                } else if (type == DayType.FOLGA && observacao.isBlank()) {
                                    observacao = "Folga"
                                } else if (type == DayType.FERIAS && observacao.isBlank()) {
                                    observacao = "Férias"
                                }
                            },
                            label = { Text(type.label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = PontoIcons.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
                if (dayType != DayType.NORMAL) {
                    Text(
                        text = "Este dia é descontado da meta mensal de horas (não gera saldo negativo).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (autoHoliday != null || dayType == DayType.FERIADO) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, extended.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when {
                                autoHoliday != null && !ignoreAutoHoliday && dayType == DayType.FERIADO -> {
                                    Text(
                                        text = "Feriado automático: ${autoHoliday.name}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Se a data estiver incorreta ou você trabalhou normalmente:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                dayType = DayType.NORMAL
                                                ignoreAutoHoliday = true
                                                val obsTrim = observacao.trim()
                                                if (obsTrim.equals(autoHoliday.name, ignoreCase = true) ||
                                                    obsTrim.equals("Feriado", ignoreCase = true)
                                                ) {
                                                    observacao = ""
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(PontoDimens.RadiusSm)
                                        ) {
                                            Text("Remover feriado", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { pickingMoveHolidayDate = true },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(PontoDimens.RadiusSm)
                                        ) {
                                            Text("Mudar data", maxLines = 1)
                                        }
                                    }
                                }
                                autoHoliday != null && ignoreAutoHoliday -> {
                                    Text(
                                        text = "Feriado automático removido (${autoHoliday.name})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            ignoreAutoHoliday = false
                                            dayType = DayType.FERIADO
                                            if (observacao.isBlank()) {
                                                observacao = autoHoliday.name
                                            }
                                        },
                                        shape = RoundedCornerShape(PontoDimens.RadiusSm)
                                    ) {
                                        Text("Restaurar feriado")
                                    }
                                }
                                dayType == DayType.FERIADO -> {
                                    Text(
                                        text = "Dia marcado como feriado",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    OutlinedButton(
                                        onClick = { pickingMoveHolidayDate = true },
                                        shape = RoundedCornerShape(PontoDimens.RadiusSm)
                                    ) {
                                        Text("Mudar data do feriado")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Inline 10-hour Daily Maximum Validation Banner
            if (exceedsTenHours || isNegativeDuration) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = PontoIcons.AlertTriangle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = if (exceedsTenHours) {
                                "Máximo permitido é de 10:00 diárias (atual: ${TimeUtils.formatDuration(rawTotal)}). Ajuste os horários para salvar."
                            } else {
                                "A saída não pode ser anterior à entrada."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // 2x2 Tactile Time Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TimeFieldCard(
                    field = TimeField.ENTRADA,
                    value = entrada,
                    onClick = { activePickerField = TimeField.ENTRADA },
                    onClear = { entrada = null },
                    modifier = Modifier.weight(1f)
                )
                TimeFieldCard(
                    field = TimeField.ALMOCO_INICIO,
                    value = almocoInicio,
                    onClick = { activePickerField = TimeField.ALMOCO_INICIO },
                    onClear = { almocoInicio = null },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TimeFieldCard(
                    field = TimeField.ALMOCO_FIM,
                    value = almocoFim,
                    onClick = { activePickerField = TimeField.ALMOCO_FIM },
                    onClear = { almocoFim = null },
                    modifier = Modifier.weight(1f)
                )
                TimeFieldCard(
                    field = TimeField.SAIDA,
                    value = saida,
                    onClick = { activePickerField = TimeField.SAIDA },
                    onClear = { saida = null },
                    modifier = Modifier.weight(1f)
                )
            }

            // Observation + Quick Chips
            Column(verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceSm)) {
                OutlinedTextField(
                    value = observacao,
                    onValueChange = { observacao = it },
                    label = { Text("Atividade / Observação") },
                    placeholder = { Text("Ex.: Atestado, Feriado ou atividade") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    singleLine = false,
                    maxLines = 3
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Atestado", "Feriado", "Folga", "Home Office").forEach { preset ->
                        AssistChip(
                            onClick = {
                                observacao = preset
                                when (preset) {
                                    "Atestado" -> dayType = DayType.ATESTADO
                                    "Feriado" -> {
                                        dayType = DayType.FERIADO
                                        ignoreAutoHoliday = false
                                    }
                                    "Folga" -> dayType = DayType.FOLGA
                                }
                            },
                            label = { Text(preset, style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(999.dp)
                        )
                    }
                }
            }

            // Secondary Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        entrada = defaults.entrada
                        almocoInicio = defaults.almocoInicio
                        almocoFim = defaults.almocoFim
                        saida = defaults.saida
                        dayType = DayType.NORMAL
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd)
                ) {
                    Icon(
                        imageVector = PontoIcons.Clock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Padrão")
                }

                OutlinedButton(
                    onClick = {
                        entrada = null
                        almocoInicio = null
                        almocoFim = null
                        saida = null
                        observacao = ""
                        dayType = DayType.NORMAL
                        if (autoHoliday != null) {
                            ignoreAutoHoliday = true
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = PontoIcons.Trash,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Limpar dia")
                }
            }

            // Primary Save Button
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSave(
                        DayRecord(
                            day = initialRecord.day,
                            entrada = entrada,
                            almocoInicio = almocoInicio,
                            almocoFim = almocoFim,
                            saida = saida,
                            observacao = observacao.trim(),
                            type = dayType,
                            ignoreAutoHoliday = if (autoHoliday != null && dayType == DayType.NORMAL) {
                                true
                            } else {
                                ignoreAutoHoliday
                            }
                        )
                    )
                },
                enabled = !exceedsTenHours && !isNegativeDuration,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(PontoDimens.RadiusMd)
            ) {
                Icon(
                    imageVector = PontoIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Salvar alterações",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    activePickerField?.let { field ->
        val currentValue = when (field) {
            TimeField.ENTRADA -> entrada ?: defaults.entrada
            TimeField.ALMOCO_INICIO -> almocoInicio ?: defaults.almocoInicio
            TimeField.ALMOCO_FIM -> almocoFim ?: defaults.almocoFim
            TimeField.SAIDA -> saida ?: defaults.saida
        }
        val parsed = TimeUtils.parse(currentValue) ?: LocalTime.of(8, 0)
        TimePickerDialog(
            title = field.label,
            initialHour = parsed.hour,
            initialMinute = parsed.minute,
            onConfirm = { formatted ->
                when (field) {
                    TimeField.ENTRADA -> entrada = formatted
                    TimeField.ALMOCO_INICIO -> almocoInicio = formatted
                    TimeField.ALMOCO_FIM -> almocoFim = formatted
                    TimeField.SAIDA -> saida = formatted
                }
                activePickerField = null
            },
            onRemove = {
                when (field) {
                    TimeField.ENTRADA -> entrada = null
                    TimeField.ALMOCO_INICIO -> almocoInicio = null
                    TimeField.ALMOCO_FIM -> almocoFim = null
                    TimeField.SAIDA -> saida = null
                }
                activePickerField = null
            },
            onDismiss = { activePickerField = null }
        )
    }

    if (pickingMoveHolidayDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickingMoveHolidayDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    pickingMoveHolidayDate = false
                    if (millis != null) {
                        val pickedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        val name = observacao.trim().ifBlank { autoHoliday?.name ?: "Feriado" }
                        onMoveHoliday(date, pickedDate, name)
                        onDismiss()
                    }
                }) {
                    Text("Mover")
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingMoveHolidayDate = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
internal fun TimeFieldCard(
    field: TimeField,
    value: String?,
    onClick: () -> Unit,
    onClear: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val extended = PontoTheme.colors
    val filled = !value.isNullOrBlank()

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(PontoDimens.RadiusMd))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(PontoDimens.RadiusMd),
        color = if (filled) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (filled) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            } else {
                extended.cardBorder
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = field.icon,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (filled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = field.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Text(
                    text = value?.takeIf { it.isNotBlank() } ?: "--:--",
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = if (filled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    }
                )
            }

            if (filled && onClear != null) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = PontoIcons.Close,
                        contentDescription = "Remover ${field.label}",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    allowRemove: Boolean = true,
    onConfirm: (String) -> Unit,
    onRemove: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PontoDimens.RadiusXl),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (allowRemove) {
                    TextButton(onClick = onRemove) {
                        Text("Remover", color = MaterialTheme.colorScheme.error)
                    }
                }
                Button(
                    onClick = { onConfirm("%02d:%02d".format(pickerState.hour, pickerState.minute)) },
                    shape = RoundedCornerShape(PontoDimens.RadiusSm)
                ) {
                    Text("OK")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
internal fun DefaultsEditorDialog(
    initial: DefaultTimes,
    onDismiss: () -> Unit,
    onSave: (DefaultTimes) -> Unit
) {
    var entrada by remember(initial) { mutableStateOf(initial.entrada) }
    var almocoInicio by remember(initial) { mutableStateOf(initial.almocoInicio) }
    var almocoFim by remember(initial) { mutableStateOf(initial.almocoFim) }
    var saida by remember(initial) { mutableStateOf(initial.saida) }
    var activePickerField by remember { mutableStateOf<TimeField?>(null) }

    val probe = DayRecord(1, entrada, almocoInicio, almocoFim, saida)
    val probeRaw = TimeUtils.rawTotalDay(probe)
    val invalid = probeRaw == null || probeRaw.isNegative || probeRaw > TimeUtils.MAX_DAILY_DURATION

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PontoDimens.RadiusXl),
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PontoIcons.Sliders,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        },
        title = { Text("Horários padrão", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Define sua jornada esperada por dia (máximo 10:00 diárias) e os horários usados no preenchimento automático.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (invalid) {
                    Text(
                        text = "A jornada padrão precisa ser positiva e de no máximo 10:00.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                TimeFieldCard(TimeField.ENTRADA, entrada, { activePickerField = TimeField.ENTRADA }, modifier = Modifier.fillMaxWidth())
                TimeFieldCard(TimeField.ALMOCO_INICIO, almocoInicio, { activePickerField = TimeField.ALMOCO_INICIO }, modifier = Modifier.fillMaxWidth())
                TimeFieldCard(TimeField.ALMOCO_FIM, almocoFim, { activePickerField = TimeField.ALMOCO_FIM }, modifier = Modifier.fillMaxWidth())
                TimeFieldCard(TimeField.SAIDA, saida, { activePickerField = TimeField.SAIDA }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(DefaultTimes(entrada, almocoInicio, almocoFim, saida)) },
                enabled = !invalid,
                shape = RoundedCornerShape(PontoDimens.RadiusSm)
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )

    activePickerField?.let { field ->
        val currentValue = when (field) {
            TimeField.ENTRADA -> entrada
            TimeField.ALMOCO_INICIO -> almocoInicio
            TimeField.ALMOCO_FIM -> almocoFim
            TimeField.SAIDA -> saida
        }
        val parsed = TimeUtils.parse(currentValue) ?: LocalTime.of(8, 0)
        TimePickerDialog(
            title = field.label,
            initialHour = parsed.hour,
            initialMinute = parsed.minute,
            allowRemove = false,
            onConfirm = { formatted ->
                when (field) {
                    TimeField.ENTRADA -> entrada = formatted
                    TimeField.ALMOCO_INICIO -> almocoInicio = formatted
                    TimeField.ALMOCO_FIM -> almocoFim = formatted
                    TimeField.SAIDA -> saida = formatted
                }
                activePickerField = null
            },
            onDismiss = { activePickerField = null }
        )
    }
}
