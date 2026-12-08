package com.example.meuprojeto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.BrazilSpHolidays
import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import java.time.DayOfWeek
import java.time.YearMonth

/**
 * Aba principal "Ponto": navegador mensal, card Hoje com batida rápida,
 * resumo de meta/banco de horas do mês (descontando feriados BR/SP e abonos) e lista diária.
 */
@Composable
fun PontoTabContent(
    state: PontoUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onPunchNow: () -> Unit,
    onUpdateDay: (DayRecord) -> Unit,
    onMoveHoliday: (fromDate: java.time.LocalDate, toDate: java.time.LocalDate, holidayName: String) -> Unit,
    onFillWeekdays: () -> Unit
) {
    var showFillWeekdaysConfirm by remember { mutableStateOf(false) }
    var editingDay by remember { mutableStateOf<DayRecord?>(null) }
    var activeFilter by remember { mutableStateOf(DayFilter.ALL) }

    val isCurrentMonth = state.selectedMonth == YearMonth.from(state.today)
    val byDay = remember(state.month) { state.month.days.associateBy { it.day } }
    val monthHolidays = remember(state.selectedMonth) {
        BrazilSpHolidays.holidaysForMonth(state.selectedMonth)
    }

    val filteredDays = remember(state.selectedMonth, byDay, monthHolidays, state.vacations, activeFilter) {
        (1..state.selectedMonth.lengthOfMonth()).filter { day ->
            val date = state.selectedMonth.atDay(day)
            val rec = byDay[day]
            val isVacation = state.vacations.periods.any { it.contains(date) }
            val effectiveType = TimeUtils.effectiveDayType(rec, monthHolidays[day], isVacation)
            val hasData = rec != null && (
                !rec.entrada.isNullOrBlank() ||
                    !rec.almocoInicio.isNullOrBlank() ||
                    !rec.almocoFim.isNullOrBlank() ||
                    !rec.saida.isNullOrBlank() ||
                    rec.observacao.isNotBlank() ||
                    rec.type != DayType.NORMAL
                )
            val isComplete = rec != null && TimeUtils.totalDay(rec) != null
            val dow = date.dayOfWeek
            val isWeekday = dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY
            when (activeFilter) {
                DayFilter.ALL -> true
                DayFilter.LOGGED -> hasData
                DayFilter.PENDING -> isWeekday && !isComplete && effectiveType == DayType.NORMAL
                DayFilter.HOLIDAYS -> effectiveType != DayType.NORMAL
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PontoDimens.SpaceLg,
            end = PontoDimens.SpaceLg,
            top = PontoDimens.SpaceSm,
            bottom = 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceMd)
    ) {
        item(key = "month_nav") {
            MonthNavigatorCard(
                selectedMonth = state.selectedMonth,
                isCurrentMonth = isCurrentMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                onJumpToday = onJumpToday
            )
        }

        if (isCurrentMonth) {
            item(key = "today_hero") {
                val todayDay = state.today.dayOfMonth
                val todayRecord = byDay[todayDay] ?: DayRecord(day = todayDay)
                val isTodayVacation = state.vacations.periods.any { it.contains(state.today) }
                TodayHeroCard(
                    today = state.today,
                    record = todayRecord,
                    defaults = state.defaults,
                    todayHoliday = TimeUtils.effectiveAutoHoliday(todayRecord, monthHolidays[todayDay]),
                    isTodayVacation = isTodayVacation,
                    onPunchNow = onPunchNow,
                    onEditToday = { editingDay = todayRecord }
                )
            }
        }

        item(key = "monthly_balance") {
            MonthlyBalanceSummaryCard(
                summary = state.monthSummary,
                currentCycle = state.currentOvertimeCycle,
                onFillWeekdays = { showFillWeekdaysConfirm = true }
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
                val isVacationDay = state.vacations.periods.any { it.contains(date) }
                DayRowCard(
                    date = date,
                    record = record,
                    autoHoliday = TimeUtils.effectiveAutoHoliday(record, monthHolidays[day]),
                    isVacationDay = isVacationDay,
                    dailyTarget = state.monthSummary.dailyTarget,
                    isToday = isToday,
                    onClick = { editingDay = record }
                )
            }
        }
    }

    editingDay?.let { currentRecord ->
        val date = state.selectedMonth.atDay(currentRecord.day)
        val isVacationDay = state.vacations.periods.any { it.contains(date) }
        DayEditorSheet(
            date = date,
            initialRecord = currentRecord,
            autoHoliday = monthHolidays[currentRecord.day],
            isVacationDay = isVacationDay,
            defaults = state.defaults,
            onDismiss = { editingDay = null },
            onSave = { updated ->
                onUpdateDay(updated)
                editingDay = null
            },
            onMoveHoliday = onMoveHoliday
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
                    "Preencher todos os dias úteis vazios de " +
                        "${state.selectedMonth.format(monthYearFormatter).capitalizePt()} com o horário padrão " +
                        "(${state.defaults.entrada} – ${state.defaults.almocoInicio} / " +
                        "${state.defaults.almocoFim} – ${state.defaults.saida})?\n\n" +
                        "Fins de semana, feriados (BR/SP), folgas, atestados e férias serão ignorados."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFillWeekdaysConfirm = false
                        onFillWeekdays()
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
