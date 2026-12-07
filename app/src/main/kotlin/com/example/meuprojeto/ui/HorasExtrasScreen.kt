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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.MonthBalanceSummary
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.data.YearOvertimeSummary
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme
import com.example.meuprojeto.ui.theme.tabular
import kotlin.math.abs

/**
 * Aba "Horas Extras": apresenta o saldo consolidado do banco de horas no mês e no ano,
 * mostrando créditos extras, saídas antecipadas (débitos) e gráfico mensal acessível.
 */
@Composable
fun HorasExtrasTabContent(
    state: PontoUiState,
    onSelectYear: (Int) -> Unit
) {
    val extended = PontoTheme.colors
    val yearSummary = state.yearSummary
    var highlightedMonth by remember(state.selectedOvertimeYear, state.selectedMonth) {
        mutableIntStateOf(
            if (state.selectedOvertimeYear == state.selectedMonth.year) {
                state.selectedMonth.monthValue
            } else {
                state.today.monthValue
            }
        )
    }

    val activeMonthSummary = yearSummary.months.firstOrNull {
        it.yearMonth.monthValue == highlightedMonth
    } ?: yearSummary.months.first()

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
        // Year Selector Card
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
                        onClick = { onSelectYear(yearSummary.year - 1) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = PontoIcons.ChevronLeft,
                            contentDescription = "Ano anterior",
                            modifier = Modifier.size(PontoDimens.IconMd)
                        )
                    }
                    Text(
                        text = "Banco de Horas · ${yearSummary.year}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = { onSelectYear(yearSummary.year + 1) },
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

        // Annual Hero Overtime Bank Card
        item(key = "annual_hero") {
            AnnualBankHeroCard(yearSummary = yearSummary)
        }

        // Selected Month Breakdown Card
        item(key = "month_highlight") {
            SelectedMonthOvertimeCard(summary = activeMonthSummary)
        }

        // Accessible Bar Chart (Jan..Dec)
        item(key = "bar_chart") {
            AnnualBalanceBarChartCard(
                months = yearSummary.months,
                selectedMonthNumber = highlightedMonth,
                onSelectMonth = { highlightedMonth = it }
            )
        }

        item(key = "table_title") {
            Text(
                text = "Detalhamento mensal (${yearSummary.year})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(yearSummary.months, key = { it.yearMonth.monthValue }) { summary ->
            MonthOvertimeRow(
                summary = summary,
                isSelected = summary.yearMonth.monthValue == highlightedMonth,
                onClick = { highlightedMonth = summary.yearMonth.monthValue }
            )
        }
    }
}

@Composable
private fun AnnualBankHeroCard(yearSummary: YearOvertimeSummary) {
    val extended = PontoTheme.colors
    val bankMinutes = yearSummary.totalBankBalance.toMinutes()
    val statusText = when {
        bankMinutes > 0 -> "Saldo positivo no ano"
        bankMinutes < 0 -> "Saldo negativo no ano"
        else -> "Saldo anual zerado"
    }
    val dotColor = when {
        bankMinutes > 0 -> extended.success
        bankMinutes < 0 -> MaterialTheme.colorScheme.error
        else -> extended.onHeroMuted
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
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                        color = extended.onHero
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Saldo acumulado do banco de horas",
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.onHeroMuted
                )
                Text(
                    text = TimeUtils.formatSignedDuration(yearSummary.totalBankBalance),
                    style = MaterialTheme.typography.displaySmall.tabular(),
                    fontWeight = FontWeight.ExtraBold,
                    color = extended.onHero
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PontoDimens.RadiusMd))
                    .background(extended.heroGlassSurface)
                    .border(1.dp, extended.heroGlassBorder, RoundedCornerShape(PontoDimens.RadiusMd))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HeroStatCol(
                    label = "Horas extras (+)",
                    value = "+${TimeUtils.formatDuration(yearSummary.totalPositiveOvertime)}",
                    modifier = Modifier.weight(1f)
                )
                HeroStatCol(
                    label = "Saídas cedo (−)",
                    value = "-${TimeUtils.formatDuration(yearSummary.totalNegativeDeficit)}",
                    modifier = Modifier.weight(1f)
                )
                HeroStatCol(
                    label = "Trabalhado",
                    value = TimeUtils.formatDuration(yearSummary.totalWorked),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroStatCol(label: String, value: String, modifier: Modifier = Modifier) {
    val extended = PontoTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = extended.onHeroMuted,
            textAlign = TextAlign.Center
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabular(),
            fontWeight = FontWeight.Bold,
            color = extended.onHero
        )
    }
}

@Composable
private fun SelectedMonthOvertimeCard(summary: MonthBalanceSummary) {
    val extended = PontoTheme.colors
    val bankMinutes = summary.overtimeBankDelta.toMinutes()
    val pillBg = when {
        bankMinutes > 0 -> extended.successContainer
        bankMinutes < 0 -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val pillFg = when {
        bankMinutes > 0 -> extended.onSuccessContainer
        bankMinutes < 0 -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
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
                        text = "Resumo do mês selecionado",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = summary.yearMonth.format(monthYearFormatter).capitalizePt(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(shape = RoundedCornerShape(999.dp), color = pillBg) {
                    Text(
                        text = TimeUtils.formatSignedDuration(summary.overtimeBankDelta),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = pillFg
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmallMetricBox(
                    label = "Meta do mês",
                    value = TimeUtils.formatDuration(summary.expectedMonthDuration),
                    sub = "${summary.requiredWorkdays} úteis",
                    modifier = Modifier.weight(1f)
                )
                SmallMetricBox(
                    label = "Realizado",
                    value = TimeUtils.formatDuration(summary.workedMonthDuration),
                    sub = "${summary.workedDaysCount} dia(s)",
                    modifier = Modifier.weight(1f)
                )
                SmallMetricBox(
                    label = "Extras / Débito",
                    value = "+${TimeUtils.formatDuration(summary.positiveOvertime)}",
                    sub = "-${TimeUtils.formatDuration(summary.negativeDeficit)}",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Saídas antes de completar a jornada diária subtraem automaticamente das suas horas extras (limite de 10:00 por dia).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SmallMetricBox(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.tabular(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AnnualBalanceBarChartCard(
    months: List<MonthBalanceSummary>,
    selectedMonthNumber: Int,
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
                Text(
                    text = "Evolução mensal do saldo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = posColor, label = "+ Extra")
                    LegendDot(color = negColor, label = "− Débito")
                }
            }

            // Bidirectional bar chart with zero center line
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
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
                val barWidth = (slotWidth * 0.56f).coerceAtLeast(8f)

                months.forEachIndexed { idx, summary ->
                    val mins = summary.overtimeBankDelta.toMinutes()
                    val ratio = (abs(mins).toFloat() / maxAbsMinutes.toFloat()).coerceIn(0f, 1f)
                    val barHeight = (ratio * (midY - 8f)).coerceAtLeast(if (mins != 0L) 6f else 2f)
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val isSelected = summary.yearMonth.monthValue == selectedMonthNumber
                    val barColor = when {
                        mins > 0L -> if (isSelected) primaryColor else posColor
                        mins < 0L -> negColor
                        else -> neutralColor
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

            // Month axis labels (clickable to select month)
            Row(modifier = Modifier.fillMaxWidth()) {
                months.forEach { summary ->
                    val mNum = summary.yearMonth.monthValue
                    val selected = mNum == selectedMonthNumber
                    val shortName = summary.yearMonth.format(shortMonthFormatter)
                        .replace(".", "")
                        .take(3)
                        .capitalizePt()
                    Text(
                        text = shortName,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelectMonth(mNum) }
                            .padding(vertical = 4.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (selected) {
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

@Composable
private fun MonthOvertimeRow(
    summary: MonthBalanceSummary,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val extended = PontoTheme.colors
    val bankMins = summary.overtimeBankDelta.toMinutes()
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.yearMonth.format(monthYearFormatter).capitalizePt(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Realizado ${TimeUtils.formatDuration(summary.workedMonthDuration)} · Meta ${TimeUtils.formatDuration(summary.expectedMonthDuration)} (${summary.requiredWorkdays} úteis)",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.size(8.dp))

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
        }
    }
}
