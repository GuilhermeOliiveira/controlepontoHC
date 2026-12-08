package com.example.meuprojeto.data

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Classificação do dia para cálculo de meta mensal, abono e banco de horas.
 */
@Serializable
enum class DayType(val label: String) {
    NORMAL("Dia normal"),
    FERIADO("Feriado"),
    FOLGA("Folga"),
    ATESTADO("Atestado"),
    FERIAS("Férias")
}

/**
 * Registro diário de marcações de ponto, classificação e observação opcional.
 * Todos os horários utilizam o formato `HH:mm`.
 */
@Serializable
data class DayRecord(
    val day: Int,
    val entrada: String? = null,
    val almocoInicio: String? = null,
    val almocoFim: String? = null,
    val saida: String? = null,
    val observacao: String = "",
    val type: DayType = DayType.NORMAL,
    val ignoreAutoHoliday: Boolean = false
)

/**
 * Codifica e decodifica a combinação (DayType, ignoreAutoHoliday) na coluna `day_type` do Supabase
 * sem exigir alteração de esquema SQL.
 */
object CloudDayTypeCodec {
    const val NORMAL_NO_HOLIDAY = "NORMAL_NO_HOLIDAY"

    fun encode(type: DayType, ignoreAutoHoliday: Boolean): String =
        if (type == DayType.NORMAL && ignoreAutoHoliday) NORMAL_NO_HOLIDAY else type.name

    fun decode(raw: String): Pair<DayType, Boolean> {
        if (raw == NORMAL_NO_HOLIDAY) return DayType.NORMAL to true
        val parsed = runCatching { DayType.valueOf(raw) }.getOrDefault(DayType.NORMAL)
        return parsed to false
    }
}

/**
 * Fila persistente de alterações locais aguardando envio para o Supabase.
 */
@Serializable
data class PendingSyncQueue(
    val pendingMonths: Set<String> = emptySet(),
    val pendingVacations: Boolean = false,
    val pendingDefaults: Boolean = false
) {
    val hasPending: Boolean
        get() = pendingMonths.isNotEmpty() || pendingVacations || pendingDefaults

    val pendingCount: Int
        get() = pendingMonths.size + (if (pendingVacations) 1 else 0) + (if (pendingDefaults) 1 else 0)
}

/**
 * Conjunto de registros de ponto pertencentes a um mês específico.
 */
@Serializable
data class MonthRecord(
    val year: Int,
    val month: Int,
    val days: List<DayRecord> = emptyList()
)

/**
 * Horários padrão utilizados no preenchimento rápido e no cálculo da meta diária esperada.
 */
@Serializable
data class DefaultTimes(
    val entrada: String = "08:00",
    val almocoInicio: String = "11:00",
    val almocoFim: String = "12:00",
    val saida: String = "17:00"
)

/**
 * Perfil do usuário autenticado (sincronizado com Supabase e cache local).
 */
@Serializable
data class UserProfile(
    val id: String = "",
    val fullName: String = "",
    val cpf: String = "",
    val email: String = "",
    val provider: String = "email"
) {
    val initials: String
        get() {
            val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase()
                parts.size == 1 -> parts.first().take(2).uppercase()
                email.isNotBlank() -> email.take(2).uppercase()
                else -> "HC"
            }
        }
}

@Serializable
enum class VacationStatus(val label: String) {
    PLANEJADA("Planejada"),
    APROVADA("Aprovada"),
    EM_ANDAMENTO("Em andamento"),
    CONCLUIDA("Concluída")
}

/**
 * Período de férias agendado ou usufruído pelo colaborador.
 * Datas armazenadas no formato ISO `YYYY-MM-DD`.
 */
@Serializable
data class VacationPeriod(
    val id: String,
    val startDate: String,
    val endDate: String,
    val sellDays: Int = 0,
    val status: VacationStatus = VacationStatus.PLANEJADA,
    val notes: String = ""
) {
    fun parsedStart(): LocalDate? = runCatching { LocalDate.parse(startDate) }.getOrNull()
    fun parsedEnd(): LocalDate? = runCatching { LocalDate.parse(endDate) }.getOrNull()

    fun totalCalendarDays(): Int {
        val s = parsedStart() ?: return 0
        val e = parsedEnd() ?: return 0
        if (e.isBefore(s)) return 0
        return (ChronoUnit.DAYS.between(s, e) + 1).toInt()
    }

    fun totalConsumedDays(): Int = totalCalendarDays() + sellDays.coerceAtLeast(0)

    fun contains(date: LocalDate): Boolean {
        val s = parsedStart() ?: return false
        val e = parsedEnd() ?: return false
        return !date.isBefore(s) && !date.isAfter(e)
    }
}

@Serializable
data class VacationConfig(
    val annualAllowanceDays: Int = 30,
    val periods: List<VacationPeriod> = emptyList()
)

/**
 * Resumo consolidado de meta, horas realizadas e banco de horas de um mês.
 */
data class MonthBalanceSummary(
    val yearMonth: YearMonth,
    val dailyTarget: Duration,
    val requiredWorkdays: Int,
    val holidaysCount: Int,
    val excusedDaysCount: Int,
    val workedDaysCount: Int,
    val expectedMonthDuration: Duration,
    val workedMonthDuration: Duration,
    val overtimeBankDelta: Duration,
    val positiveOvertime: Duration,
    val negativeDeficit: Duration,
    val monthGoalBalance: Duration,
    val cappedDaysCount: Int
)

/**
 * Resumo anual de horas extras e banco de horas.
 */
data class YearOvertimeSummary(
    val year: Int,
    val months: List<MonthBalanceSummary>,
    val totalWorked: Duration,
    val totalExpected: Duration,
    val totalBankBalance: Duration,
    val totalPositiveOvertime: Duration,
    val totalNegativeDeficit: Duration
)

/**
 * Utilitários de cálculo de jornada (teto de 10h diárias), banco de horas, feriados e serial do Excel.
 */
object TimeUtils {
    val MAX_DAILY_DURATION: Duration = Duration.ofHours(10)

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    // Época padrão do Excel no Windows (1899-12-30 compensa o bug histórico de 1900 ser tratado como bissexto)
    private val excelEpoch: LocalDate = LocalDate.of(1899, 12, 30)

    fun parse(value: String?): LocalTime? {
        if (value.isNullOrBlank()) return null
        return runCatching { LocalTime.parse(value.trim(), timeFormatter) }.getOrNull()
    }

    fun format(time: LocalTime): String = time.format(timeFormatter)

    fun fractionOfDay(time: LocalTime): Double = time.toSecondOfDay() / 86400.0

    /**
     * Duração bruta trabalhada no dia (sem aplicar o limite diário de 10h).
     */
    fun rawTotalDay(record: DayRecord): Duration? {
        val entrada = parse(record.entrada) ?: return null
        val saida = parse(record.saida) ?: return null
        val total = Duration.between(entrada, saida)
        val almIni = parse(record.almocoInicio)
        val almFim = parse(record.almocoFim)
        val almoco = if (almIni != null && almFim != null) {
            Duration.between(almIni, almFim)
        } else {
            Duration.ZERO
        }
        return total.minus(almoco)
    }

    /**
     * Duração efetiva contabilizada no dia, respeitando o teto máximo de 10 horas diárias.
     */
    fun totalDay(record: DayRecord): Duration? {
        val raw = rawTotalDay(record) ?: return null
        return if (raw > MAX_DAILY_DURATION) MAX_DAILY_DURATION else raw
    }

    fun exceedsDailyLimit(record: DayRecord): Boolean {
        val raw = rawTotalDay(record) ?: return false
        return raw > MAX_DAILY_DURATION
    }

    fun expectedDailyDuration(defaults: DefaultTimes): Duration {
        val calculated = totalDay(
            DayRecord(
                day = 1,
                entrada = defaults.entrada,
                almocoInicio = defaults.almocoInicio,
                almocoFim = defaults.almocoFim,
                saida = defaults.saida
            )
        )
        return if (calculated != null && !calculated.isNegative && !calculated.isZero) {
            calculated
        } else {
            Duration.ofHours(8)
        }
    }

    fun totalMonth(month: MonthRecord): Duration {
        val daysInMonth = YearMonth.of(month.year, month.month).lengthOfMonth()
        var sum = Duration.ZERO
        for (record in month.days) {
            if (record.day in 1..daysInMonth) {
                val d = totalDay(record)
                if (d != null && !d.isNegative) {
                    sum = sum.plus(d)
                }
            }
        }
        return sum
    }

    fun effectiveAutoHoliday(record: DayRecord?, autoHoliday: Holiday?): Holiday? =
        if (record?.ignoreAutoHoliday == true) null else autoHoliday

    fun effectiveDayType(
        record: DayRecord?,
        autoHoliday: Holiday?,
        isVacationDay: Boolean
    ): DayType {
        val activeAutoHoliday = effectiveAutoHoliday(record, autoHoliday)
        return when {
            record != null && record.type != DayType.NORMAL -> record.type
            isVacationDay -> DayType.FERIAS
            activeAutoHoliday != null -> DayType.FERIADO
            else -> DayType.NORMAL
        }
    }

    /**
     * Calcula a meta do mês (descontando fins de semana, feriados BR/SP, folgas, atestados e férias)
     * e o saldo de banco de horas (onde saídas antecipadas subtraem das horas extras acumuladas).
     */
    fun computeMonthSummary(
        month: MonthRecord,
        defaults: DefaultTimes,
        vacations: List<VacationPeriod> = emptyList()
    ): MonthBalanceSummary {
        val ym = YearMonth.of(month.year, month.month)
        val daysInMonth = ym.lengthOfMonth()
        val dailyTarget = expectedDailyDuration(defaults)
        val autoHolidays = BrazilSpHolidays.holidaysForMonth(ym)
        val byDay = month.days.associateBy { it.day }

        var requiredWorkdays = 0
        var holidaysCount = 0
        var excusedDaysCount = 0
        var workedDaysCount = 0
        var workedMonthDuration = Duration.ZERO
        var positiveOvertime = Duration.ZERO
        var negativeDeficit = Duration.ZERO
        var cappedDaysCount = 0

        for (day in 1..daysInMonth) {
            val date = ym.atDay(day)
            val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
            val record = byDay[day]
            val autoHoliday = autoHolidays[day]
            val isInVacation = vacations.any { it.contains(date) }

            val effectiveType = effectiveDayType(record, autoHoliday, isInVacation)

            val isHoliday = effectiveType == DayType.FERIADO
            val isExcused = effectiveType == DayType.FOLGA ||
                effectiveType == DayType.ATESTADO ||
                effectiveType == DayType.FERIAS

            if (!isWeekend) {
                when {
                    isHoliday -> holidaysCount++
                    isExcused -> excusedDaysCount++
                    else -> requiredWorkdays++
                }
            } else if (isHoliday) {
                holidaysCount++
            }

            val worked = record?.let { totalDay(it) }
            if (worked != null && !worked.isNegative) {
                workedDaysCount++
                workedMonthDuration = workedMonthDuration.plus(worked)
                if (exceedsDailyLimit(record)) {
                    cappedDaysCount++
                }

                // Se trabalhou em dia não exigido (FDS, feriado, folga, férias, atestado), 100% conta como hora extra
                val dayRequirement = if (isWeekend || isHoliday || isExcused) Duration.ZERO else dailyTarget
                val delta = worked.minus(dayRequirement)
                if (delta.isNegative) {
                    negativeDeficit = negativeDeficit.plus(delta.abs())
                } else if (!delta.isZero) {
                    positiveOvertime = positiveOvertime.plus(delta)
                }
            }
        }

        val expectedMonthDuration = dailyTarget.multipliedBy(requiredWorkdays.toLong())
        val overtimeBankDelta = positiveOvertime.minus(negativeDeficit)
        val monthGoalBalance = workedMonthDuration.minus(expectedMonthDuration)

        return MonthBalanceSummary(
            yearMonth = ym,
            dailyTarget = dailyTarget,
            requiredWorkdays = requiredWorkdays,
            holidaysCount = holidaysCount,
            excusedDaysCount = excusedDaysCount,
            workedDaysCount = workedDaysCount,
            expectedMonthDuration = expectedMonthDuration,
            workedMonthDuration = workedMonthDuration,
            overtimeBankDelta = overtimeBankDelta,
            positiveOvertime = positiveOvertime,
            negativeDeficit = negativeDeficit,
            monthGoalBalance = monthGoalBalance,
            cappedDaysCount = cappedDaysCount
        )
    }

    fun computeYearSummary(
        year: Int,
        monthsByNumber: Map<Int, MonthRecord>,
        defaults: DefaultTimes,
        vacations: List<VacationPeriod> = emptyList()
    ): YearOvertimeSummary {
        val summaries = (1..12).map { m ->
            val rec = monthsByNumber[m] ?: MonthRecord(year = year, month = m)
            computeMonthSummary(rec, defaults, vacations)
        }
        return YearOvertimeSummary(
            year = year,
            months = summaries,
            totalWorked = summaries.fold(Duration.ZERO) { acc, s -> acc.plus(s.workedMonthDuration) },
            totalExpected = summaries.fold(Duration.ZERO) { acc, s -> acc.plus(s.expectedMonthDuration) },
            totalBankBalance = summaries.fold(Duration.ZERO) { acc, s -> acc.plus(s.overtimeBankDelta) },
            totalPositiveOvertime = summaries.fold(Duration.ZERO) { acc, s -> acc.plus(s.positiveOvertime) },
            totalNegativeDeficit = summaries.fold(Duration.ZERO) { acc, s -> acc.plus(s.negativeDeficit) }
        )
    }

    fun formatDuration(duration: Duration): String {
        val totalMinutes = duration.toMinutes().coerceAtLeast(0)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return "%d:%02d".format(hours, minutes)
    }

    fun formatSignedDuration(duration: Duration): String {
        val minutes = duration.toMinutes()
        if (minutes == 0L) return "0:00"
        val sign = if (minutes > 0L) "+" else "-"
        val absMinutes = kotlin.math.abs(minutes)
        return "$sign%d:%02d".format(absMinutes / 60, absMinutes % 60)
    }

    fun excelSerial(ym: YearMonth): Double {
        return ChronoUnit.DAYS.between(excelEpoch, ym.atDay(1)).toDouble()
    }
}
