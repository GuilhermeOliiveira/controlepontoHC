package com.example.meuprojeto.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.MonthRecord
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme
import com.example.meuprojeto.ui.theme.tabular
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val ptBrLocale: Locale = Locale.forLanguageTag("pt-BR")
internal val monthYearFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", ptBrLocale)
internal val todayFullFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, dd 'de' MMM", ptBrLocale)
internal val editorDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", ptBrLocale)
internal val shortWeekdayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", ptBrLocale)

internal enum class DayFilter(val label: String) {
    ALL("Todos"),
    LOGGED("Lançados"),
    PENDING("Pendentes")
}

internal fun String.capitalizePt(): String =
    replaceFirstChar { if (it.isLowerCase()) it.titlecase(ptBrLocale) else it.toString() }

@Composable
internal fun MonthNavigatorCard(
    selectedMonth: YearMonth,
    isCurrentMonth: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpToday: () -> Unit
) {
    val extended = PontoTheme.colors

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
                onClick = onPrevious,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = PontoIcons.ChevronLeft,
                    contentDescription = "Mês anterior",
                    modifier = Modifier.size(PontoDimens.IconMd),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PontoDimens.SpaceSm)
            ) {
                Text(
                    text = selectedMonth.format(monthYearFormatter).capitalizePt(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!isCurrentMonth) {
                    Surface(
                        onClick = onJumpToday,
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Hoje",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = PontoIcons.ChevronRight,
                    contentDescription = "Próximo mês",
                    modifier = Modifier.size(PontoDimens.IconMd),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
internal fun TodayHeroCard(
    today: LocalDate,
    record: DayRecord,
    defaults: DefaultTimes,
    onPunchNow: () -> Unit,
    onEditToday: () -> Unit
) {
    val extended = PontoTheme.colors
    val haptic = LocalHapticFeedback.current

    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = LocalTime.now()
            delay(15_000L)
        }
    }

    val nextStepIndex = when {
        record.entrada.isNullOrBlank() -> 0
        record.almocoInicio.isNullOrBlank() -> 1
        record.almocoFim.isNullOrBlank() -> 2
        record.saida.isNullOrBlank() -> 3
        else -> 4
    }

    val (statusLabel, statusDotColor) = when (nextStepIndex) {
        0 -> "Aguardando entrada" to extended.onHeroMuted
        1 -> "Em expediente" to extended.success
        2 -> "Em intervalo" to extended.warning
        3 -> "Retorno registrado" to extended.success
        else -> "Jornada concluída" to extended.success
    }

    val (ctaLabel, ctaIcon, canPunch) = when (nextStepIndex) {
        0 -> Triple("Registrar Entrada", PontoIcons.LogIn, true)
        1 -> Triple("Início do Almoço", PontoIcons.Coffee, true)
        2 -> Triple("Fim do Almoço", PontoIcons.Coffee, true)
        3 -> Triple("Registrar Saída", PontoIcons.LogOut, true)
        else -> Triple("Dia completo", PontoIcons.CheckCircle, false)
    }

    val expectedDailyMinutes = remember(defaults) {
        TimeUtils.totalDay(
            DayRecord(
                day = 1,
                entrada = defaults.entrada,
                almocoInicio = defaults.almocoInicio,
                almocoFim = defaults.almocoFim,
                saida = defaults.saida
            )
        )?.toMinutes()?.coerceAtLeast(60L) ?: 480L
    }

    val workedDuration = TimeUtils.totalDay(record)
    val progressTarget = when {
        workedDuration != null && !workedDuration.isNegative ->
            (workedDuration.toMinutes().toFloat() / expectedDailyMinutes.toFloat()).coerceIn(0f, 1f)
        nextStepIndex == 0 -> 0f
        else -> (nextStepIndex / 4f) * 0.75f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 300),
        label = "dailyProgress"
    )

    val ctaContainerColor by animateColorAsState(
        targetValue = if (canPunch) extended.accentCta else extended.heroGlassSurface,
        animationSpec = tween(durationMillis = 220),
        label = "ctaBg"
    )
    val ctaContentColor by animateColorAsState(
        targetValue = if (canPunch) extended.onAccentCta else extended.onHero,
        animationSpec = tween(durationMillis = 220),
        label = "ctaFg"
    )

    val gradientBrush = Brush.linearGradient(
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
            .background(gradientBrush)
            .border(
                width = 1.dp,
                color = extended.heroGlassBorder,
                shape = RoundedCornerShape(PontoDimens.RadiusXl)
            )
            .padding(PontoDimens.SpaceXl)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceLg)) {
            // Top Header: Status + Date on left, Live Clock + Edit on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                                    .background(statusDotColor)
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.onHero
                            )
                        }
                    }

                    Text(
                        text = today.format(todayFullFormatter).capitalizePt(),
                        style = MaterialTheme.typography.titleMedium,
                        color = extended.onHeroMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = TimeUtils.format(currentTime),
                        style = MaterialTheme.typography.displaySmall.tabular(),
                        color = extended.onHero
                    )
                    IconButton(
                        onClick = onEditToday,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = PontoIcons.Edit,
                            contentDescription = "Editar horários de hoje",
                            modifier = Modifier.size(PontoDimens.IconMd),
                            tint = extended.onHero
                        )
                    }
                }
            }

            // Frosted Glass 4-Step Timeline Strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PontoDimens.RadiusMd))
                    .background(extended.heroGlassSurface)
                    .border(
                        width = 1.dp,
                        color = extended.heroGlassBorder,
                        shape = RoundedCornerShape(PontoDimens.RadiusMd)
                    )
                    .padding(PontoDimens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceMd)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HeroPunchSlot(
                        label = "Entrada",
                        value = record.entrada,
                        isNext = nextStepIndex == 0,
                        modifier = Modifier.weight(1f)
                    )
                    HeroPunchSlot(
                        label = "Alm. Ini",
                        value = record.almocoInicio,
                        isNext = nextStepIndex == 1,
                        modifier = Modifier.weight(1f)
                    )
                    HeroPunchSlot(
                        label = "Alm. Fim",
                        value = record.almocoFim,
                        isNext = nextStepIndex == 2,
                        modifier = Modifier.weight(1f)
                    )
                    HeroPunchSlot(
                        label = "Saída",
                        value = record.saida,
                        isNext = nextStepIndex == 3,
                        modifier = Modifier.weight(1f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Progresso da jornada",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onHeroMuted
                        )
                        Text(
                            text = workedDuration?.let {
                                "${TimeUtils.formatDuration(it)} / ${TimeUtils.formatDuration(Duration.ofMinutes(expectedDailyMinutes))}"
                            } ?: "Meta ${TimeUtils.formatDuration(Duration.ofMinutes(expectedDailyMinutes))}",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = extended.onHero,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (nextStepIndex == 4) extended.success else extended.onHero,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            // Primary Punch CTA Button
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPunchNow()
                },
                enabled = canPunch,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                shape = RoundedCornerShape(PontoDimens.RadiusMd),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ctaContainerColor,
                    contentColor = ctaContentColor,
                    disabledContainerColor = extended.heroGlassSurface,
                    disabledContentColor = extended.onHero
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = if (canPunch) 4.dp else 0.dp,
                    pressedElevation = 1.dp
                )
            ) {
                AnimatedContent(
                    targetState = ctaLabel to ctaIcon,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                    label = "punchCtaContent"
                ) { (label, icon) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroPunchSlot(
    label: String,
    value: String?,
    isNext: Boolean,
    modifier: Modifier = Modifier
) {
    val extended = PontoTheme.colors
    val filled = !value.isNullOrBlank()

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isNext) extended.onHero else extended.onHeroMuted,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    when {
                        filled -> Color.White.copy(alpha = 0.16f)
                        isNext -> Color.White.copy(alpha = 0.08f)
                        else -> Color.Transparent
                    }
                )
                .then(
                    if (isNext) {
                        Modifier.border(
                            1.dp,
                            extended.onHero.copy(alpha = 0.55f),
                            RoundedCornerShape(8.dp)
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = value?.takeIf { it.isNotBlank() } ?: "--:--",
                style = MaterialTheme.typography.bodyMedium.tabular(),
                fontWeight = if (filled || isNext) FontWeight.Bold else FontWeight.Medium,
                color = if (filled) extended.onHero else extended.onHeroMuted.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
internal fun MonthlyKpiRow(
    selectedMonth: YearMonth,
    month: MonthRecord
) {
    val totalDuration = remember(month) { TimeUtils.totalMonth(month) }
    val stats = remember(selectedMonth, month) {
        val daysInMonth = selectedMonth.lengthOfMonth()
        val weekdays = (1..daysInMonth).count { day ->
            val dow = selectedMonth.atDay(day).dayOfWeek
            dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY
        }
        val loggedDays = month.days.count {
            it.day in 1..daysInMonth && TimeUtils.totalDay(it)?.let { d -> !d.isNegative } == true
        }
        val avgMinutes = if (loggedDays > 0) totalDuration.toMinutes() / loggedDays else 0L
        Triple(loggedDays, weekdays, Duration.ofMinutes(avgMinutes))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PontoDimens.SpaceSm)
    ) {
        KpiCard(
            label = "Total mensal",
            value = TimeUtils.formatDuration(totalDuration),
            highlight = true,
            modifier = Modifier.weight(1f)
        )
        KpiCard(
            label = "Dias lançados",
            value = "${stats.first}/${stats.second}",
            highlight = false,
            modifier = Modifier.weight(1f)
        )
        KpiCard(
            label = "Média / dia",
            value = if (stats.first > 0) TimeUtils.formatDuration(stats.third) else "--:--",
            highlight = false,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val extended = PontoTheme.colors

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(PontoDimens.RadiusMd),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else extended.cardBorder
        ),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.tabular(),
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun DaySectionHeader(
    activeFilter: DayFilter,
    onFilterChange: (DayFilter) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceSm)) {
        Text(
            text = "Registros do mês",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PontoDimens.SpaceSm)
        ) {
            DayFilter.entries.forEach { filter ->
                val selected = filter == activeFilter
                FilterChip(
                    selected = selected,
                    onClick = { onFilterChange(filter) },
                    label = {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    leadingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = PontoIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(PontoDimens.IconSm)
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
    }
}

@Composable
internal fun DayRowCard(
    date: LocalDate,
    record: DayRecord,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val extended = PontoTheme.colors
    val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val dayTotal = TimeUtils.totalDay(record)
    val hasAnyTime = !record.entrada.isNullOrBlank() ||
        !record.almocoInicio.isNullOrBlank() ||
        !record.almocoFim.isNullOrBlank() ||
        !record.saida.isNullOrBlank()
    val weekdayShort = date.format(shortWeekdayFormatter).replace(".", "").take(3).uppercase(ptBrLocale)

    val cardBg = if (isWeekend && !isToday) extended.weekendSurface else MaterialTheme.colorScheme.surface
    val cardBorder = when {
        isToday -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, extended.cardBorder)
    }

    val badgeBg = when {
        isToday -> MaterialTheme.colorScheme.primary
        isWeekend -> extended.dateBadgeWeekend
        else -> extended.dateBadgeNeutral
    }
    val badgeFg = when {
        isToday -> MaterialTheme.colorScheme.onPrimary
        isWeekend -> extended.onDateBadgeWeekend
        else -> extended.onDateBadgeNeutral
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(PontoDimens.RadiusLg))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "Dia ${date.dayOfMonth}, $weekdayShort. Toque para editar."
            },
        shape = RoundedCornerShape(PontoDimens.RadiusLg),
        color = cardBg,
        border = cardBorder,
        shadowElevation = if (isToday) 2.dp else 0.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Date Badge
                Column(
                    modifier = Modifier
                        .width(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeBg)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "%02d".format(date.dayOfMonth),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                    Text(
                        text = weekdayShort,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg.copy(alpha = 0.9f)
                    )
                }

                // 4 Time Columns
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CompactTimeCell("Entr", record.entrada, Modifier.weight(1f))
                    CompactTimeCell("A.Ini", record.almocoInicio, Modifier.weight(1f))
                    CompactTimeCell("A.Fim", record.almocoFim, Modifier.weight(1f))
                    CompactTimeCell("Saída", record.saida, Modifier.weight(1f))
                }

                // Status / Total Pill
                Box(
                    modifier = Modifier.width(64.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    when {
                        dayTotal != null && !dayTotal.isNegative -> {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = extended.successContainer
                            ) {
                                Text(
                                    text = TimeUtils.formatDuration(dayTotal),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = extended.onSuccessContainer
                                )
                            }
                        }
                        hasAnyTime -> {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = extended.warningContainer
                            ) {
                                Text(
                                    text = "Aberto",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = extended.onWarningContainer
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = "—",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }

            if (record.observacao.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extended.obsChipBg
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = PontoIcons.NoteText,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = extended.onObsChip
                        )
                        Text(
                            text = record.observacao,
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.onObsChip,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTimeCell(
    label: String,
    value: String?,
    modifier: Modifier = Modifier
) {
    val filled = !value.isNullOrBlank()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            maxLines = 1
        )
        Text(
            text = value?.takeIf { it.isNotBlank() } ?: "--:--",
            style = MaterialTheme.typography.bodySmall.tabular(),
            fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Normal,
            color = if (filled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            },
            maxLines = 1
        )
    }
}

@Composable
internal fun PontoBottomBar(
    monthTotal: Duration,
    onFillWeekdays: () -> Unit
) {
    val extended = PontoTheme.colors

    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = PontoDimens.SpaceLg, vertical = PontoDimens.SpaceMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Total do mês",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = TimeUtils.formatDuration(monthTotal),
                    style = MaterialTheme.typography.headlineSmall.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedButton(
                onClick = onFillWeekdays,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(PontoDimens.RadiusMd),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = PontoIcons.CalendarCheck,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Preencher úteis",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
