package com.example.meuprojeto.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PontoScreen(viewModel: PontoViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showExportMenu by remember { mutableStateOf(false) }
    var showDefaultsDialog by remember { mutableStateOf(false) }
    var showFillWeekdaysConfirm by remember { mutableStateOf(false) }
    var editingDay by remember { mutableStateOf<DayRecord?>(null) }
    var activeFilter by remember { mutableStateOf(DayFilter.ALL) }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            viewModel.exportTo(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val isCurrentMonth = state.selectedMonth == YearMonth.from(state.today)
    val byDay = remember(state.month) { state.month.days.associateBy { it.day } }
    val monthTotal = remember(state.month) { TimeUtils.totalMonth(state.month) }

    val filteredDays = remember(state.selectedMonth, byDay, activeFilter) {
        (1..state.selectedMonth.lengthOfMonth()).filter { day ->
            val rec = byDay[day]
            val hasData = rec != null && (
                !rec.entrada.isNullOrBlank() ||
                    !rec.almocoInicio.isNullOrBlank() ||
                    !rec.almocoFim.isNullOrBlank() ||
                    !rec.saida.isNullOrBlank() ||
                    rec.observacao.isNotBlank()
                )
            val isComplete = rec != null && TimeUtils.totalDay(rec) != null
            val dow = state.selectedMonth.atDay(day).dayOfWeek
            val isWeekday = dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY
            when (activeFilter) {
                DayFilter.ALL -> true
                DayFilter.LOGGED -> hasData
                DayFilter.PENDING -> isWeekday && !isComplete && rec?.observacao.isNullOrBlank()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PontoIcons.Clock,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column {
                            Text(
                                text = "ControlePontoHC",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Controle de horas",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showDefaultsDialog = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = PontoIcons.Sliders,
                            contentDescription = "Configurar horários padrão",
                            modifier = Modifier.size(PontoDimens.IconMd),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box(modifier = Modifier.padding(end = 8.dp)) {
                        FilledTonalButton(
                            onClick = { showExportMenu = true },
                            modifier = Modifier.height(40.dp),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                imageVector = PontoIcons.FileSpreadsheet,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Exportar",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false },
                            shape = RoundedCornerShape(PontoDimens.RadiusMd)
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = PontoIcons.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = { Text("Salvar planilha (.xlsx)") },
                                onClick = {
                                    showExportMenu = false
                                    saveDocumentLauncher.launch(viewModel.suggestedFileName())
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = PontoIcons.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = { Text("Compartilhar…") },
                                onClick = {
                                    showExportMenu = false
                                    scope.launch {
                                        runCatching {
                                            val uri = viewModel.exportForShare()
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, "Compartilhar planilha")
                                            )
                                        }.onFailure { err ->
                                            snackbarHostState.showSnackbar(
                                                "Erro ao compartilhar: ${err.localizedMessage ?: "desconhecido"}"
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        },
        bottomBar = {
            PontoBottomBar(
                monthTotal = monthTotal,
                onFillWeekdays = { showFillWeekdaysConfirm = true }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = PontoDimens.SpaceLg,
                end = PontoDimens.SpaceLg,
                top = PontoDimens.SpaceSm,
                bottom = PontoDimens.Space2xl
            ),
            verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceMd)
        ) {
            item(key = "month_nav") {
                MonthNavigatorCard(
                    selectedMonth = state.selectedMonth,
                    isCurrentMonth = isCurrentMonth,
                    onPrevious = viewModel::previousMonth,
                    onNext = viewModel::nextMonth,
                    onJumpToday = viewModel::jumpToCurrentMonth
                )
            }

            if (isCurrentMonth) {
                item(key = "today_hero") {
                    val todayRecord = byDay[state.today.dayOfMonth] ?: DayRecord(day = state.today.dayOfMonth)
                    TodayHeroCard(
                        today = state.today,
                        record = todayRecord,
                        defaults = state.defaults,
                        onPunchNow = viewModel::punchNow,
                        onEditToday = { editingDay = todayRecord }
                    )
                }
            }

            item(key = "monthly_kpis") {
                MonthlyKpiRow(
                    selectedMonth = state.selectedMonth,
                    month = state.month
                )
            }

            item(key = "section_header") {
                Spacer(modifier = Modifier.height(2.dp))
                DaySectionHeader(
                    activeFilter = activeFilter,
                    onFilterChange = { activeFilter = it }
                )
            }

            if (filteredDays.isEmpty()) {
                item(key = "empty_filter") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhum dia encontrado neste filtro.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filteredDays, key = { it }) { day ->
                    val date = state.selectedMonth.atDay(day)
                    val record = byDay[day] ?: DayRecord(day = day)
                    val isToday = isCurrentMonth && day == state.today.dayOfMonth
                    DayRowCard(
                        date = date,
                        record = record,
                        isToday = isToday,
                        onClick = { editingDay = record }
                    )
                }
            }
        }
    }

    editingDay?.let { currentRecord ->
        val date = state.selectedMonth.atDay(currentRecord.day)
        DayEditorSheet(
            date = date,
            initialRecord = currentRecord,
            defaults = state.defaults,
            onDismiss = { editingDay = null },
            onSave = { updated ->
                viewModel.updateDay(updated)
                editingDay = null
            }
        )
    }

    if (showDefaultsDialog) {
        DefaultsEditorDialog(
            initial = state.defaults,
            onDismiss = { showDefaultsDialog = false },
            onSave = { newDefaults ->
                viewModel.saveDefaults(newDefaults)
                showDefaultsDialog = false
            }
        )
    }

    if (showFillWeekdaysConfirm) {
        AlertDialog(
            onDismissRequest = { showFillWeekdaysConfirm = false },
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
                        imageVector = PontoIcons.CalendarCheck,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            },
            title = { Text("Preencher dias úteis") },
            text = {
                Text(
                    "Preencher todos os dias úteis (segunda a sexta) vazios e sem observação de " +
                        "${state.selectedMonth.format(monthYearFormatter).capitalizePt()} com o horário padrão " +
                        "(${state.defaults.entrada} – ${state.defaults.almocoInicio} / " +
                        "${state.defaults.almocoFim} – ${state.defaults.saida})?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFillWeekdaysConfirm = false
                        viewModel.fillAllWeekdaysWithDefault()
                    },
                    shape = RoundedCornerShape(PontoDimens.RadiusSm)
                ) {
                    Text("Preencher")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFillWeekdaysConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
