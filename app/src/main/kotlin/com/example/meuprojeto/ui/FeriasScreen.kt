package com.example.meuprojeto.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.VacationConfig
import com.example.meuprojeto.data.VacationPeriod
import com.example.meuprojeto.data.VacationStatus
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme
import com.example.meuprojeto.ui.theme.tabular
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Aba "Férias": controle de saldo anual, agendamento de períodos, abono pecuniário
 * e abatimento automático na meta mensal de horas.
 */
@Composable
fun FeriasTabContent(
    vacations: VacationConfig,
    today: LocalDate,
    onSavePeriod: (VacationPeriod) -> Unit,
    onDeletePeriod: (String) -> Unit,
    onUpdateAllowance: (Int) -> Unit
) {
    val extended = PontoTheme.colors
    var editingPeriod by remember { mutableStateOf<VacationPeriod?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }
    var showAllowanceDialog by remember { mutableStateOf(false) }
    var deletingPeriod by remember { mutableStateOf<VacationPeriod?>(null) }

    val usedDays = remember(vacations.periods) {
        vacations.periods.sumOf { it.totalConsumedDays() }
    }
    val remainingDays = (vacations.annualAllowanceDays - usedDays).coerceAtLeast(0)
    val nextVacation = remember(vacations.periods, today) {
        vacations.periods
            .mapNotNull { period -> period.parsedStart()?.let { start -> period to start } }
            .filter { (_, start) -> !start.isBefore(today) }
            .minByOrNull { (_, start) -> start }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PontoDimens.SpaceLg,
            end = PontoDimens.SpaceLg,
            top = PontoDimens.SpaceSm,
            bottom = PontoDimens.Space2xl
        ),
        verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceMd)
    ) {
        item(key = "vacation_hero") {
            VacationHeroCard(
                allowance = vacations.annualAllowanceDays,
                used = usedDays,
                remaining = remainingDays,
                nextVacation = nextVacation,
                today = today,
                onEditAllowance = { showAllowanceDialog = true }
            )
        }

        item(key = "add_vacation_btn") {
            Button(
                onClick = { showNewDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(PontoDimens.RadiusMd),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extended.accentCta,
                    contentColor = extended.onAccentCta
                )
            ) {
                Icon(
                    imageVector = PontoIcons.Plus,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Agendar período de férias",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        item(key = "vacation_info") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusMd),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = PontoIcons.CalendarCheck,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Dias dentro de um período de férias são descontados automaticamente da sua meta mensal de horas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item(key = "list_header") {
            Text(
                text = "Períodos cadastrados",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (vacations.periods.isEmpty()) {
            item(key = "empty_vacations") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PontoDimens.RadiusLg),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = PontoIcons.Sun,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Nenhuma férias agendada ainda",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Adicione períodos de 10, 15, 20 ou 30 dias para controlar seu saldo e atualizar sua meta mensal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(vacations.periods, key = { it.id }) { period ->
                VacationPeriodCard(
                    period = period,
                    onEdit = { editingPeriod = period },
                    onDelete = { deletingPeriod = period }
                )
            }
        }
    }

    if (showNewDialog) {
        VacationEditorDialog(
            initial = null,
            today = today,
            onDismiss = { showNewDialog = false },
            onSave = { period ->
                onSavePeriod(period)
                showNewDialog = false
            }
        )
    }

    editingPeriod?.let { current ->
        VacationEditorDialog(
            initial = current,
            today = today,
            onDismiss = { editingPeriod = null },
            onSave = { period ->
                onSavePeriod(period)
                editingPeriod = null
            }
        )
    }

    if (showAllowanceDialog) {
        AllowanceEditorDialog(
            currentDays = vacations.annualAllowanceDays,
            onDismiss = { showAllowanceDialog = false },
            onSave = { days ->
                onUpdateAllowance(days)
                showAllowanceDialog = false
            }
        )
    }

    deletingPeriod?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingPeriod = null },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            title = { Text("Remover férias") },
            text = { Text("Deseja remover este período de férias do seu controle?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePeriod(target.id)
                        deletingPeriod = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Remover")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPeriod = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun VacationHeroCard(
    allowance: Int,
    used: Int,
    remaining: Int,
    nextVacation: Pair<VacationPeriod, LocalDate>?,
    today: LocalDate,
    onEditAllowance: () -> Unit
) {
    val extended = PontoTheme.colors
    val progress = if (allowance > 0) (used.toFloat() / allowance.toFloat()).coerceIn(0f, 1f) else 0f
    val gradient = Brush.linearGradient(
        colors = listOf(extended.heroGradientStart, extended.heroGradientMid, extended.heroGradientEnd)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PontoDimens.RadiusXl))
            .background(gradient)
            .border(1.dp, extended.heroGlassBorder, RoundedCornerShape(PontoDimens.RadiusXl))
            .padding(PontoDimens.SpaceXl)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Saldo disponível de férias",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onHeroMuted
                    )
                    Text(
                        text = "$remaining dias",
                        style = MaterialTheme.typography.displaySmall.tabular(),
                        fontWeight = FontWeight.ExtraBold,
                        color = extended.onHero
                    )
                }

                IconButton(
                    onClick = onEditAllowance,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = PontoIcons.Sliders,
                        contentDescription = "Alterar saldo anual de férias",
                        modifier = Modifier.size(20.dp),
                        tint = extended.onHero
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Utilizados / agendados: $used dias",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.onHeroMuted
                    )
                    Text(
                        text = "Direito: $allowance dias",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = extended.onHero
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = extended.onHero,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    strokeCap = StrokeCap.Round
                )
            }

            nextVacation?.let { (period, startDate) ->
                val daysUntil = ChronoUnit.DAYS.between(today, startDate).coerceAtLeast(0)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extended.heroGlassSurface,
                    border = BorderStroke(1.dp, extended.heroGlassBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Próximas férias",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.onHeroMuted
                            )
                            Text(
                                text = "${startDate.format(brDateFormatter)} · ${period.totalCalendarDays()} dias",
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = extended.onHero
                            )
                        }
                        Text(
                            text = if (daysUntil == 0L) "Começa hoje!" else "Em $daysUntil d",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = extended.onHero
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VacationPeriodCard(
    period: VacationPeriod,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val extended = PontoTheme.colors
    val startStr = period.parsedStart()?.format(brDateFormatter) ?: period.startDate
    val endStr = period.parsedEnd()?.format(brDateFormatter) ?: period.endDate
    val (statusBg, statusFg) = when (period.status) {
        VacationStatus.APROVADA, VacationStatus.EM_ANDAMENTO ->
            extended.successContainer to extended.onSuccessContainer
        VacationStatus.PLANEJADA ->
            extended.warningContainer to extended.onWarningContainer
        VacationStatus.CONCLUIDA ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PontoDimens.RadiusLg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(999.dp), color = statusBg) {
                    Text(
                        text = period.status.label,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusFg
                    )
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = PontoIcons.Edit,
                            contentDescription = "Editar período de férias",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = PontoIcons.Trash,
                            contentDescription = "Remover período de férias",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Text(
                text = "$startStr  →  $endStr",
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold
            )

            Text(
                text = buildString {
                    append("${period.totalCalendarDays()} dias de descanso")
                    if (period.sellDays > 0) {
                        append(" · ${period.sellDays} dias vendidos (abono)")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (period.notes.isNotBlank()) {
                Text(
                    text = period.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun VacationEditorDialog(
    initial: VacationPeriod?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (VacationPeriod) -> Unit
) {
    var startDate by remember {
        mutableStateOf(initial?.parsedStart() ?: today.plusDays(15))
    }
    var endDate by remember {
        mutableStateOf(initial?.parsedEnd() ?: today.plusDays(29))
    }
    var sellDays by remember { mutableIntStateOf(initial?.sellDays ?: 0) }
    var status by remember { mutableStateOf(initial?.status ?: VacationStatus.PLANEJADA) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    val validRange = !endDate.isBefore(startDate)
    val daysCount = if (validRange) (ChronoUnit.DAYS.between(startDate, endDate) + 1).toInt() else 0

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PontoDimens.RadiusXl),
        title = { Text(if (initial == null) "Agendar férias" else "Editar férias") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { pickingStart = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Início", style = MaterialTheme.typography.labelSmall)
                            Text(startDate.format(brDateFormatter), style = MaterialTheme.typography.labelLarge.tabular())
                        }
                    }
                    OutlinedButton(
                        onClick = { pickingEnd = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Fim", style = MaterialTheme.typography.labelSmall)
                            Text(endDate.format(brDateFormatter), style = MaterialTheme.typography.labelLarge.tabular())
                        }
                    }
                }

                // Quick duration presets
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 15, 20, 30).forEach { d ->
                        AssistChip(
                            onClick = { endDate = startDate.plusDays((d - 1).toLong()) },
                            label = { Text("$d dias") }
                        )
                    }
                }

                Text(
                    text = if (validRange) {
                        "Duração selecionada: $daysCount dia(s)"
                    } else {
                        "A data final deve ser igual ou posterior à inicial."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (validRange) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )

                // Abono pecuniário (vender dias)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Abono (vender dias)", style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { sellDays = (sellDays - 1).coerceAtLeast(0) },
                            enabled = sellDays > 0
                        ) { Text("−") }
                        Text(
                            text = "$sellDays d",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { sellDays = (sellDays + 1).coerceAtMost(10) },
                            enabled = sellDays < 10
                        ) { Text("+") }
                    }
                }

                // Status chips
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VacationStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observação (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    maxLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        VacationPeriod(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            startDate = startDate.toString(),
                            endDate = endDate.toString(),
                            sellDays = sellDays,
                            status = status,
                            notes = notes.trim()
                        )
                    )
                },
                enabled = validRange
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

    if (pickingStart) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickingStart = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        startDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        if (endDate.isBefore(startDate)) {
                            endDate = startDate.plusDays(14)
                        }
                    }
                    pickingStart = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStart = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (pickingEnd) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = endDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickingEnd = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        endDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    pickingEnd = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingEnd = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun AllowanceEditorDialog(
    currentDays: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var days by remember { mutableIntStateOf(currentDays) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PontoDimens.RadiusXl),
        title = { Text("Direito anual de férias") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Padrão CLT: 30 dias por período aquisitivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedButton(onClick = { days = (days - 1).coerceAtLeast(1) }) { Text("−") }
                    Text(
                        text = "$days dias",
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(onClick = { days = (days + 1).coerceAtMost(60) }) { Text("+") }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(days) }) { Text("Salvar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
