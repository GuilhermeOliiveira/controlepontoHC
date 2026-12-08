package com.example.meuprojeto.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.MonthBalanceSummary
import com.example.meuprojeto.data.OvertimeCycleStatus
import com.example.meuprojeto.data.OvertimeCycleSummary
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme
import com.example.meuprojeto.ui.theme.tabular
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private enum class ExtrasViewMode {
    CURRENT_CYCLE,
    HISTORY
}

private enum class HistoryMonthsFilter {
    CYCLE,
    ALL
}

private val brCycleDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val shortBrDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")

/**
 * Aba "Extras" (Banco de Horas) redesenhada segundo UI/UX Pro Max (Minimalism & Swiss Style + Progressive Disclosure):
 * - "Ciclo atual": um único foco no ciclo quadrimestral vigente (4 meses), com saldo protagonista e 4 meses clicáveis.
 * - "Histórico anual": seletor de ano, 3 ciclos de 4 meses selecionáveis, gráfico compacto e lista filtrável.
 */
@Composable
fun HorasExtrasTabContent(
    state: PontoUiState,
    onSelectYear: (Int) -> Unit,
    onOpenMonth: (YearMonth) -> Unit = {}
) {
    val extended = PontoTheme.colors
    var viewMode by rememberSaveable { mutableStateOf(ExtrasViewMode.CURRENT_CYCLE) }
    var historyFilter by rememberSaveable { mutableStateOf(HistoryMonthsFilter.CYCLE) }

    val yearCycles = state.yearOvertimeCycles
    val defaultCycleId = remember(yearCycles) {
        yearCycles.firstOrNull { it.status == OvertimeCycleStatus.ACTIVE }?.cycle?.id
            ?: yearCycles.firstOrNull()?.cycle?.id.orEmpty()
    }
    var selectedCycleId by rememberSaveable { mutableStateOf(defaultCycleId) }

    LaunchedEffect(yearCycles, defaultCycleId) {
        if (yearCycles.none { it.cycle.id == selectedCycleId }) {
            selectedCycleId = defaultCycleId
        }
    }

    val selectedHistoryCycle = yearCycles.firstOrNull { it.cycle.id == selectedCycleId }
        ?: yearCycles.firstOrNull()

    val highlightedCycleMonths = remember(selectedHistoryCycle, state.yearSummary.year) {
        selectedHistoryCycle?.cycle?.months
            ?.filter { it.year == state.yearSummary.year }
            ?.map { it.monthValue }
            ?.toSet()
            ?: emptySet()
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
        // Segmented Control (Ciclo atual | Histórico anual)
        item(key = "segmented_control") {
            ExtrasSegmentedToggle(
                selectedMode = viewMode,
                onSelect = { viewMode = it }
            )
        }

        if (viewMode == ExtrasViewMode.CURRENT_CYCLE) {
            item(key = "current_cycle_hero") {
                CurrentCycleHeroCard(cycleSummary = state.currentOvertimeCycle)
            }

            item(key = "cycle_months_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "Meses deste ciclo (4 meses)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Toque para abrir",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "cycle_months_card") {
                GroupedCycleMonthsCard(
                    months = state.currentOvertimeCycle.months,
                    showCycleBoundaries = true,
                    onOpenMonth = onOpenMonth
                )
            }

            item(key = "cycle_rule_footer") {
                Text(
                    text = "Regra: ciclos de 4 meses (Fev–Mai, Jun–Set, Out–Jan). Ao fechar, as horas são pagas e o banco zera no dia 1º.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        } else {
            item(key = "year_selector") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PontoDimens.RadiusLg),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    shadowElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PontoDimens.SpaceSm, vertical = PontoDimens.SpaceXs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onSelectYear(state.yearSummary.year - 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = PontoIcons.ChevronLeft,
                                contentDescription = "Ano anterior",
                                modifier = Modifier.size(PontoDimens.IconMd)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Histórico ${state.yearSummary.year}",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Toque em um ciclo de 4 meses para filtrar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onSelectYear(state.yearSummary.year + 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = PontoIcons.ChevronRight,
                                contentDescription = "Próximo ano",
                                modifier = Modifier.size(PontoDimens.IconMd)
                            )
                        }
                    }
                }
            }

            item(key = "year_cycles_selector") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    yearCycles.forEach { cs ->
                        SelectableCycleCard(
                            summary = cs,
                            isSelected = selectedHistoryCycle?.cycle?.id == cs.cycle.id,
                            onClick = {
                                selectedCycleId = cs.cycle.id
                                historyFilter = HistoryMonthsFilter.CYCLE
                            }
                        )
                    }
                }
            }

            item(key = "bar_chart") {
                CompactAnnualBarChartCard(
                    year = state.yearSummary.year,
                    selectedCycleLabel = selectedHistoryCycle?.cycle?.label,
                    months = state.yearSummary.months,
                    highlightedMonths = if (historyFilter == HistoryMonthsFilter.ALL) {
                        (1..12).toSet()
                    } else {
                        highlightedCycleMonths
                    },
                    onSelectMonth = { monthNum ->
                        onOpenMonth(YearMonth.of(state.yearSummary.year, monthNum))
                    }
                )
            }

            item(key = "history_filter_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = historyFilter == HistoryMonthsFilter.CYCLE,
                            onClick = { historyFilter = HistoryMonthsFilter.CYCLE },
                            label = {
                                Text(
                                    text = "Ciclo selecionado (4m)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                        FilterChip(
                            selected = historyFilter == HistoryMonthsFilter.ALL,
                            onClick = { historyFilter = HistoryMonthsFilter.ALL },
                            label = {
                                Text(
                                    text = "Todos os 12 meses",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                    if (selectedHistoryCycle != null && historyFilter == HistoryMonthsFilter.CYCLE) {
                        Text(
                            text = "Zera e paga em ${selectedHistoryCycle.cycle.nextResetDate.format(brCycleDateFormatter)}",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            item(key = "history_months_list") {
                val displayedMonths = if (historyFilter == HistoryMonthsFilter.CYCLE && selectedHistoryCycle != null) {
                    selectedHistoryCycle.months
                } else {
                    state.yearSummary.months
                }
                GroupedCycleMonthsCard(
                    months = displayedMonths,
                    showCycleBoundaries = false,
                    onOpenMonth = onOpenMonth
                )
            }

            item(key = "history_annual_footer") {
                Text(
                    text = "Total trabalhado no ano: ${TimeUtils.formatDuration(state.yearSummary.totalWorked)} · Extras somadas: +${TimeUtils.formatDuration(state.yearSummary.totalPositiveOvertime)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ExtrasSegmentedToggle(
    selectedMode: ExtrasViewMode,
    onSelect: (ExtrasViewMode) -> Unit
) {
    val extended = PontoTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PontoDimens.RadiusLg),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                ExtrasViewMode.CURRENT_CYCLE to "Ciclo atual",
                ExtrasViewMode.HISTORY to "Histórico anual"
            ).forEach { (mode, label) ->
                val isSelected = selectedMode == mode
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(PontoDimens.RadiusMd))
                        .semantics {
                            selected = isSelected
                        }
                        .clickable(role = Role.Tab) { onSelect(mode) },
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (isSelected) 1.dp else 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentCycleHeroCard(cycleSummary: OvertimeCycleSummary) {
    val extended = PontoTheme.colors
    val cycle = cycleSummary.cycle
    val bankMins = cycleSummary.totalBankBalance.toMinutes()

    val statusText = when {
        cycleSummary.isClosingDay -> "Fecha hoje · ${cycle.label}"
        cycleSummary.isResetDay -> "Novo ciclo iniciado hoje · ${cycle.label}"
        cycleSummary.isClosingSoon -> "Fecha em ${cycleSummary.daysRemaining} dia(s) · ${cycle.label}"
        else -> "Ciclo atual · ${cycle.label}"
    }
    val helperText = when {
        bankMins > 0L -> "Saldo positivo acumulado para compensar ou receber no fechamento."
        bankMins < 0L -> "Saldo devedor a compensar antes do fechamento do ciclo."
        else -> "Banco de horas zerado neste ciclo até o momento."
    }
    val dotColor = if (cycleSummary.isClosingSoon || cycleSummary.isClosingDay) {
        extended.warning
    } else {
        extended.success
    }

    val gradient = Brush.linearGradient(
        colors = listOf(
            extended.heroGradientStart,
            extended.heroGradientMid,
            extended.heroGradientEnd
        )
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PontoDimens.RadiusXl))
            .background(gradient)
            .border(1.dp, extended.heroGlassBorder, RoundedCornerShape(PontoDimens.RadiusXl))
            .padding(PontoDimens.SpaceXl)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = extended.heroGlassSurface,
                border = BorderStroke(1.dp, extended.heroGlassBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = extended.onHero
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Saldo do banco neste ciclo (4 meses)",
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.onHeroMuted
                )
                Text(
                    text = TimeUtils.formatSignedDuration(cycleSummary.totalBankBalance),
                    style = MaterialTheme.typography.displayMedium.tabular(),
                    fontWeight = FontWeight.ExtraBold,
                    color = extended.onHero
                )
                Text(
                    text = helperText,
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.onHeroMuted
                )
            }

            // 2 Essential Metrics Side by Side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = extended.heroGlassSurface,
                    border = BorderStroke(1.dp, extended.heroGlassBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Extras (+)",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onHeroMuted
                        )
                        Text(
                            text = "+${TimeUtils.formatDuration(cycleSummary.totalPositiveOvertime)}",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            fontWeight = FontWeight.ExtraBold,
                            color = extended.onHero
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = extended.heroGlassSurface,
                    border = BorderStroke(1.dp, extended.heroGlassBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Saídas (−)",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onHeroMuted
                        )
                        Text(
                            text = "-${TimeUtils.formatDuration(cycleSummary.totalNegativeDeficit)}",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            fontWeight = FontWeight.ExtraBold,
                            color = extended.onHero
                        )
                    }
                }
            }

            // Timeline Progress + Reset Date Note
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Abriu ${cycle.startDate.format(brCycleDateFormatter)}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = extended.onHeroMuted
                    )
                    Text(
                        text = if (cycleSummary.isClosingDay) {
                            "Fecha hoje (${cycle.endDate.format(brCycleDateFormatter)})"
                        } else {
                            "Fecha ${cycle.endDate.format(brCycleDateFormatter)} · faltam ${cycleSummary.daysRemaining}d"
                        },
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        fontWeight = FontWeight.SemiBold,
                        color = extended.onHero
                    )
                }

                LinearProgressIndicator(
                    progress = { cycleSummary.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = extended.success,
                    trackColor = extended.heroGlassSurface,
                    strokeCap = StrokeCap.Round
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = PontoIcons.Calendar,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = extended.onHeroMuted
                    )
                    Text(
                        text = "Em ${cycle.nextResetDate.format(brCycleDateFormatter)} o banco zera para pagamento e inicia ${cycle.nextCycleLabel}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onHero
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupedCycleMonthsCard(
    months: List<MonthBalanceSummary>,
    showCycleBoundaries: Boolean,
    onOpenMonth: (YearMonth) -> Unit
) {
    val extended = PontoTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PontoDimens.RadiusLg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            months.forEachIndexed { index, summary ->
                val bankMins = summary.overtimeBankDelta.toMinutes()
                val hasEntries = !summary.workedMonthDuration.isZero ||
                    !summary.positiveOvertime.isZero ||
                    !summary.negativeDeficit.isZero

                val pillBg = when {
                    bankMins > 0 -> extended.successContainer
                    bankMins < 0 -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val pillFg = when {
                    bankMins > 0 -> extended.onSuccessContainer
                    bankMins < 0 -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .clickable { onOpenMonth(summary.yearMonth) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = summary.yearMonth.format(monthYearFormatter).capitalizePt(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (showCycleBoundaries && index == 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = extended.successContainer
                                ) {
                                    Text(
                                        text = "Início · Zera",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = extended.onSuccessContainer
                                    )
                                }
                            } else if (showCycleBoundaries && index == months.lastIndex) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = extended.warningContainer
                                ) {
                                    Text(
                                        text = "Fechamento",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = extended.onWarningContainer
                                    )
                                }
                            } else if (!showCycleBoundaries) {
                                val (cycleLabel, _, _) = TimeUtils.cycleTagForMonth(summary.yearMonth.monthValue)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = cycleLabel,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (hasEntries || !showCycleBoundaries) {
                                "${TimeUtils.formatDuration(summary.workedMonthDuration)} trabalhadas · meta ${TimeUtils.formatDuration(summary.expectedMonthDuration)}"
                            } else {
                                "Sem lançamentos ainda"
                            },
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pillBg
                        ) {
                            Text(
                                text = TimeUtils.formatSignedDuration(summary.overtimeBankDelta),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = pillFg
                            )
                        }
                        Icon(
                            imageVector = PontoIcons.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (index < months.lastIndex) {
                    HorizontalDivider(color = extended.cardBorder)
                }
            }
        }
    }
}

@Composable
private fun SelectableCycleCard(
    summary: OvertimeCycleSummary,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val extended = PontoTheme.colors
    val bankMins = summary.totalBankBalance.toMinutes()
    val (statusLabel, badgeBg, badgeFg) = when {
        summary.status == OvertimeCycleStatus.CLOSED -> Triple(
            "Encerrado · Pago",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        summary.status == OvertimeCycleStatus.UPCOMING -> Triple(
            "Próximo",
            extended.dateBadgeNeutral,
            extended.onDateBadgeNeutral
        )
        summary.isClosingDay -> Triple(
            "Fecha hoje",
            extended.warningContainer,
            extended.onWarningContainer
        )
        summary.isClosingSoon -> Triple(
            "Fecha em ${summary.daysRemaining}d",
            extended.warningContainer,
            extended.onWarningContainer
        )
        else -> Triple(
            "Em andamento",
            extended.successContainer,
            extended.onSuccessContainer
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(PontoDimens.RadiusMd))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(PontoDimens.RadiusMd),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else extended.cardBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = summary.cycle.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                        Text(
                            text = statusLabel,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        )
                    }
                }
                Text(
                    text = "${summary.cycle.startDate.format(shortBrDateFormatter)} – ${summary.cycle.endDate.format(shortBrDateFormatter)}",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = TimeUtils.formatSignedDuration(summary.totalBankBalance),
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.ExtraBold,
                color = when {
                    bankMins > 0L -> extended.success
                    bankMins < 0L -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun CompactAnnualBarChartCard(
    year: Int,
    selectedCycleLabel: String?,
    months: List<MonthBalanceSummary>,
    highlightedMonths: Set<Int>,
    onSelectMonth: (Int) -> Unit
) {
    val extended = PontoTheme.colors
    val posColor = extended.success
    val negColor = MaterialTheme.colorScheme.error
    val neutralColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary

    val maxAbsMinutes = remember(months) {
        months.maxOfOrNull { abs(it.overtimeBankDelta.toMinutes()) }?.coerceAtLeast(60L) ?: 60L
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PontoDimens.RadiusLg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(PontoDimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Saldo mensal em $year",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (!selectedCycleLabel.isNullOrBlank()) {
                        Text(
                            text = "Ciclo $selectedCycleLabel em destaque",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = posColor, label = "+ Extra")
                    LegendDot(color = negColor, label = "− Débito")
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
            ) {
                val midY = size.height / 2f
                drawLine(
                    color = neutralColor,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 2f
                )

                val count = months.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.54f).coerceAtLeast(8f)

                months.forEachIndexed { idx, summary ->
                    val mins = summary.overtimeBankDelta.toMinutes()
                    val ratio = (abs(mins).toFloat() / maxAbsMinutes.toFloat()).coerceIn(0f, 1f)
                    val barHeight = (ratio * (midY - 8f)).coerceAtLeast(if (mins != 0L) 6f else 2f)
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val inCycle = summary.yearMonth.monthValue in highlightedMonths
                    val alpha = if (inCycle) 1f else 0.3f
                    val barColor = when {
                        mins > 0L -> if (inCycle) posColor else primaryColor.copy(alpha = alpha)
                        mins < 0L -> negColor.copy(alpha = alpha)
                        else -> neutralColor.copy(alpha = alpha)
                    }

                    val topY = if (mins >= 0L) midY - barHeight else midY
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, topY),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                months.forEach { summary ->
                    val mNum = summary.yearMonth.monthValue
                    val inCycle = mNum in highlightedMonths
                    val shortName = summary.yearMonth.format(shortMonthFormatter)
                        .replace(".", "")
                        .take(3)
                        .capitalizePt()
                    Text(
                        text = shortName,
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (inCycle) 1f else 0.45f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelectMonth(mNum) }
                            .padding(vertical = 4.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (inCycle) FontWeight.Bold else FontWeight.Medium,
                        color = if (inCycle) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
