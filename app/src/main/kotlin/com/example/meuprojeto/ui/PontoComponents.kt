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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.Holiday
import com.example.meuprojeto.data.MonthBalanceSummary
import com.example.meuprojeto.data.OvertimeCycleSummary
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
internal val shortMonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", ptBrLocale)
internal val todayFullFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, dd 'de' MMM", ptBrLocale)
internal val editorDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", ptBrLocale)
internal val shortWeekdayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", ptBrLocale)
internal val brDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", ptBrLocale)

internal enum class DayFilter(val label: String) {
    ALL("Todos"),
    LOGGED("Lançados"),
    PENDING("Pendentes"),
    HOLIDAYS("Feriados / Abonos")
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
    todayHoliday: Holiday?,
    isTodayVacation: Boolean,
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

    val activeHoliday = TimeUtils.effectiveAutoHoliday(record, todayHoliday)
    val effectiveType = TimeUtils.effectiveDayType(record, todayHoliday, isTodayVacation)
    val (statusLabel, statusDotColor) = when {
        effectiveType == DayType.FERIAS -> "Em férias" to extended.warning
        effectiveType == DayType.ATESTADO -> "Atestado médico" to extended.warning
        effectiveType == DayType.FOLGA -> "Dia de folga" to extended.onHeroMuted
        effectiveType == DayType.FERIADO -> (activeHoliday?.name ?: "Feriado") to extended.warning
        nextStepIndex == 0 -> "Aguardando entrada" to extended.onHeroMuted
        nextStepIndex == 1 -> "Em expediente" to extended.success
        nextStepIndex == 2 -> "Em intervalo" to extended.warning
        nextStepIndex == 3 -> "Retorno registrado" to extended.success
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
        TimeUtils.expectedDailyDuration(defaults).toMinutes().coerceAtLeast(60L)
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
                                color = extended.onHero,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                    HeroPunchSlot("Entrada", record.entrada, nextStepIndex == 0, Modifier.weight(1f))
                    HeroPunchSlot("Alm. Ini", record.almocoInicio, nextStepIndex == 1, Modifier.weight(1f))
                    HeroPunchSlot("Alm. Fim", record.almocoFim, nextStepIndex == 2, Modifier.weight(1f))
                    HeroPunchSlot("Saída", record.saida, nextStepIndex == 3, Modifier.weight(1f))
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Jornada (máx. 10:00/dia)",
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

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPunchNow()
                },
                enabled = canPunch,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonthlyBalanceSummaryCard(
    summary: MonthBalanceSummary,
    currentCycle: OvertimeCycleSummary? = null,
    onFillWeekdays: () -> Unit
) {
    val extended = PontoTheme.colors
    val bankMinutes = summary.overtimeBankDelta.toMinutes()
    val bankBg = when {
        bankMinutes > 0 -> extended.successContainer
        bankMinutes < 0 -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val bankFg = when {
        bankMinutes > 0 -> extended.onSuccessContainer
        bankMinutes < 0 -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bankStatusText = when {
        bankMinutes > 0 -> "Banco positivo"
        bankMinutes < 0 -> "Banco negativo"
        else -> "Banco zerado"
    }

    val goalProgress = if (summary.expectedMonthDuration.toMinutes() > 0) {
        (summary.workedMonthDuration.toMinutes().toFloat() /
            summary.expectedMonthDuration.toMinutes().toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PontoDimens.RadiusLg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder),
        shadowElevation = 1.dp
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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Meta do mês (descontando feriados/FDS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = TimeUtils.formatDuration(summary.workedMonthDuration),
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "/ ${TimeUtils.formatDuration(summary.expectedMonthDuration)}",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bankBg
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = bankStatusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = bankFg
                        )
                        Text(
                            text = TimeUtils.formatSignedDuration(summary.overtimeBankDelta),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = bankFg
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { goalProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniInfoPill("${summary.requiredWorkdays} dias úteis")
                if (summary.holidaysCount > 0) {
                    MiniInfoPill("${summary.holidaysCount} feriado(s) BR/SP")
                }
                if (summary.excusedDaysCount > 0) {
                    MiniInfoPill("${summary.excusedDaysCount} folga/atestado/férias")
                }
                MiniInfoPill("Extras: ${TimeUtils.formatDuration(summary.positiveOvertime)}")
                if (!summary.negativeDeficit.isZero) {
                    MiniInfoPill("Saídas cedo: -${TimeUtils.formatDuration(summary.negativeDeficit)}")
                }
            }

            if (currentCycle != null) {
                val brFmt = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
                val (bannerBg, bannerFg, bannerBorder) = when {
                    currentCycle.isClosingSoon -> Triple(
                        extended.warningContainer,
                        extended.onWarningContainer,
                        extended.warning.copy(alpha = 0.45f)
                    )
                    currentCycle.isResetDay -> Triple(
                        extended.successContainer,
                        extended.onSuccessContainer,
                        extended.success.copy(alpha = 0.45f)
                    )
                    else -> Triple(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        extended.cardBorder
                    )
                }
                val daysText = when {
                    currentCycle.isClosingDay -> "Fecha hoje!"
                    currentCycle.isResetDay -> "Novo ciclo iniciado hoje (banco zerado)"
                    else -> "Faltam ${currentCycle.daysRemaining} dia(s)"
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = bannerBg,
                    border = BorderStroke(1.dp, bannerBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = PontoIcons.Calendar,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp),
                            tint = bannerFg
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Ciclo ${currentCycle.cycle.shortLabel} · fecha ${currentCycle.cycle.endDate.format(brFmt)} · $daysText",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = bannerFg
                            )
                            Text(
                                text = "Saldo do ciclo: ${TimeUtils.formatSignedDuration(currentCycle.totalBankBalance)} · Zera e paga em ${currentCycle.cycle.nextResetDate.format(brFmt)}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = bannerFg.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onFillWeekdays,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(PontoDimens.RadiusMd),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Icon(
                    imageVector = PontoIcons.CalendarCheck,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Preencher dias úteis",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MiniInfoPill(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PontoDimens.SpaceSm),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
    autoHoliday: Holiday?,
    isVacationDay: Boolean,
    dailyTarget: Duration,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val extended = PontoTheme.colors
    val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val activeHoliday = TimeUtils.effectiveAutoHoliday(record, autoHoliday)
    val effectiveType = TimeUtils.effectiveDayType(record, autoHoliday, isVacationDay)

    val dayTotal = TimeUtils.totalDay(record)
    val hasAnyTime = !record.entrada.isNullOrBlank() ||
        !record.almocoInicio.isNullOrBlank() ||
        !record.almocoFim.isNullOrBlank() ||
        !record.saida.isNullOrBlank()
    val weekdayShort = date.format(shortWeekdayFormatter).replace(".", "").take(3).uppercase(ptBrLocale)

    val dayRequirement = if (isWeekend || effectiveType != DayType.NORMAL) Duration.ZERO else dailyTarget
    val dayDelta = dayTotal?.takeIf { !it.isNegative }?.minus(dayRequirement)

    val cardBg = when {
        isToday -> MaterialTheme.colorScheme.surface
        isWeekend || effectiveType != DayType.NORMAL -> extended.weekendSurface
        else -> MaterialTheme.colorScheme.surface
    }
    val cardBorder = when {
        isToday -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, extended.cardBorder)
    }

    val badgeBg = when {
        isToday -> MaterialTheme.colorScheme.primary
        effectiveType == DayType.FERIADO -> extended.warningContainer
        effectiveType == DayType.ATESTADO || effectiveType == DayType.FOLGA || effectiveType == DayType.FERIAS ->
            MaterialTheme.colorScheme.secondaryContainer
        isWeekend -> extended.dateBadgeWeekend
        else -> extended.dateBadgeNeutral
    }
    val badgeFg = when {
        isToday -> MaterialTheme.colorScheme.onPrimary
        effectiveType == DayType.FERIADO -> extended.onWarningContainer
        effectiveType == DayType.ATESTADO || effectiveType == DayType.FOLGA || effectiveType == DayType.FERIAS ->
            MaterialTheme.colorScheme.onSecondaryContainer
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CompactTimeCell("Entr", record.entrada, Modifier.weight(1f))
                    CompactTimeCell("A.Ini", record.almocoInicio, Modifier.weight(1f))
                    CompactTimeCell("A.Fim", record.almocoFim, Modifier.weight(1f))
                    CompactTimeCell("Saída", record.saida, Modifier.weight(1f))
                }

                Column(
                    modifier = Modifier.width(68.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    when {
                        dayTotal != null && !dayTotal.isNegative -> {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = extended.successContainer
                            ) {
                                Text(
                                    text = TimeUtils.formatDuration(dayTotal),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = extended.onSuccessContainer
                                )
                            }
                            if (dayDelta != null && !dayDelta.isZero) {
                                Text(
                                    text = TimeUtils.formatSignedDuration(dayDelta),
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = if (dayDelta.isNegative) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        extended.success
                                    }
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
                        effectiveType != DayType.NORMAL -> {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = effectiveType.label,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeFg,
                                    maxLines = 1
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

            // Holiday / Type / Observation footer chips
            val statusCaption = buildString {
                if (effectiveType == DayType.FERIADO && activeHoliday != null) {
                    append("${activeHoliday.name} (${activeHoliday.scope.label})")
                } else if (effectiveType != DayType.NORMAL) {
                    append(effectiveType.label)
                }
                if (record.observacao.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(record.observacao)
                }
            }

            if (statusCaption.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (effectiveType == DayType.FERIADO) {
                        extended.warningContainer.copy(alpha = 0.6f)
                    } else {
                        extended.obsChipBg
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (effectiveType == DayType.FERIADO) PontoIcons.Calendar else PontoIcons.NoteText,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (effectiveType == DayType.FERIADO) extended.onWarningContainer else extended.onObsChip
                        )
                        Text(
                            text = statusCaption,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (effectiveType == DayType.FERIADO) extended.onWarningContainer else extended.onObsChip,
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
