package com.example.meuprojeto.data

import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Registro diário de marcações de ponto e observação opcional.
 * Todos os horários utilizam o formato `HH:mm`.
 */
@Serializable
data class DayRecord(
    val day: Int,
    val entrada: String? = null,
    val almocoInicio: String? = null,
    val almocoFim: String? = null,
    val saida: String? = null,
    val observacao: String = ""
)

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
 * Horários padrão utilizados no preenchimento rápido de dias individuais ou dias úteis.
 */
@Serializable
data class DefaultTimes(
    val entrada: String = "08:00",
    val almocoInicio: String = "11:00",
    val almocoFim: String = "12:00",
    val saida: String = "17:00"
)

/**
 * Utilitários de cálculo de jornada, formatação de durações e conversão para o formato serial do Excel.
 */
object TimeUtils {
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    // Época padrão do Excel no Windows (1899-12-30 compensa o bug histórico de 1900 ser tratado como bissexto)
    private val excelEpoch: LocalDate = LocalDate.of(1899, 12, 30)

    fun parse(value: String?): LocalTime? {
        if (value.isNullOrBlank()) return null
        return runCatching { LocalTime.parse(value.trim(), timeFormatter) }.getOrNull()
    }

    fun format(time: LocalTime): String = time.format(timeFormatter)

    fun fractionOfDay(time: LocalTime): Double = time.toSecondOfDay() / 86400.0

    fun totalDay(record: DayRecord): Duration? {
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

    fun formatDuration(duration: Duration): String {
        val totalMinutes = duration.toMinutes().coerceAtLeast(0)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return "%d:%02d".format(hours, minutes)
    }

    fun excelSerial(ym: YearMonth): Double {
        return ChronoUnit.DAYS.between(excelEpoch, ym.atDay(1)).toDouble()
    }
}
