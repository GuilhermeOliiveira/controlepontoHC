package com.example.meuprojeto

import com.example.meuprojeto.data.CloudDayTypeCodec
import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.MonthRecord
import com.example.meuprojeto.data.OvertimeCycleStatus
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.data.VacationPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

class TimeUtilsTest {
    @Test
    fun excelSerialMatchesExpectedDates() {
        assertEquals(46327.0, TimeUtils.excelSerial(YearMonth.of(2026, 11)), 0.0)
        assertEquals(46357.0, TimeUtils.excelSerial(YearMonth.of(2026, 12)), 0.0)
    }

    @Test
    fun totalDayComputesWorkedHoursMinusLunch() {
        val record = DayRecord(
            day = 1,
            entrada = "08:00",
            almocoInicio = "11:00",
            almocoFim = "12:00",
            saida = "17:00"
        )
        assertEquals(Duration.ofHours(8), TimeUtils.totalDay(record))
        assertFalse(TimeUtils.exceedsDailyLimit(record))
    }

    @Test
    fun totalDayEnforcesTenHourDailyCap() {
        val longDay = DayRecord(
            day = 1,
            entrada = "07:00",
            almocoInicio = "12:00",
            almocoFim = "13:00",
            saida = "19:00"
        )
        assertEquals(Duration.ofHours(11), TimeUtils.rawTotalDay(longDay))
        assertEquals(Duration.ofHours(10), TimeUtils.totalDay(longDay))
        assertTrue(TimeUtils.exceedsDailyLimit(longDay))
    }

    @Test
    fun totalDayWithoutLunchCountsEntradaToSaida() {
        val record = DayRecord(day = 2, entrada = "09:00", saida = "13:30")
        assertEquals(Duration.ofMinutes(270), TimeUtils.totalDay(record))
    }

    @Test
    fun totalDayReturnsNullWhenEntradaOrSaidaMissing() {
        assertNull(TimeUtils.totalDay(DayRecord(day = 3, entrada = "08:00")))
        assertNull(TimeUtils.totalDay(DayRecord(day = 4, saida = "17:00")))
    }

    @Test
    fun formatDurationAndSignedDurationWorkCorrectly() {
        val duration = Duration.ofHours(152).plusMinutes(30)
        assertEquals("152:30", TimeUtils.formatDuration(duration))
        assertEquals("+2:15", TimeUtils.formatSignedDuration(Duration.ofMinutes(135)))
        assertEquals("-1:30", TimeUtils.formatSignedDuration(Duration.ofMinutes(-90)))
        assertEquals("0:00", TimeUtils.formatSignedDuration(Duration.ZERO))
    }

    @Test
    fun computeMonthSummarySubtractsSpHolidaysExcusedDaysVacationsAndEarlyDepartures() {
        // Julho/2026: 23 dias seg-sex, menos 09/07 (quinta - Revolução Constitucionalista SP) = 22 úteis.
        // Marcamos dia 06 como Atestado e férias de 20 a 24 (5 dias úteis) -> 22 - 1 - 5 = 16 dias úteis exigidos (128:00).
        // Dia 01 (quarta): 9:00 (+1:00 extra)
        // Dia 02 (quinta): 6:30 (-1:30 saída antecipada -> subtrai da hora extra!)
        // Dia 04 (sábado): 2:00 (+2:00 extra 100%)
        // Saldo líquido do banco = +1:00 - 1:30 + 2:00 = +1:30
        val month = MonthRecord(
            year = 2026,
            month = 7,
            days = listOf(
                DayRecord(1, "08:00", "12:00", "13:00", "18:00"),
                DayRecord(2, "08:00", "12:00", "13:00", "15:30"),
                DayRecord(4, "09:00", null, null, "11:00"),
                DayRecord(6, type = DayType.ATESTADO, observacao = "Atestado")
            )
        )
        val vacations = listOf(
            VacationPeriod(id = "v1", startDate = "2026-07-20", endDate = "2026-07-24")
        )
        val summary = TimeUtils.computeMonthSummary(month, DefaultTimes(), vacations)

        assertEquals(16, summary.requiredWorkdays)
        assertEquals(1, summary.holidaysCount)
        assertEquals(6, summary.excusedDaysCount)
        assertEquals(Duration.ofHours(128), summary.expectedMonthDuration)
        assertEquals(Duration.ofMinutes(17 * 60 + 30), summary.workedMonthDuration)
        assertEquals(Duration.ofHours(3), summary.positiveOvertime)
        assertEquals(Duration.ofMinutes(90), summary.negativeDeficit)
        assertEquals(Duration.ofMinutes(90), summary.overtimeBankDelta)
    }

    @Test
    fun computeYearSummaryAggregatesBankAcrossMonths() {
        val jan = MonthRecord(2026, 1, listOf(DayRecord(2, "08:00", "12:00", "13:00", "18:00"))) // +1:00
        val feb = MonthRecord(2026, 2, listOf(DayRecord(2, "08:00", "12:00", "13:00", "16:30"))) // -0:30
        val yearSummary = TimeUtils.computeYearSummary(2026, mapOf(1 to jan, 2 to feb), DefaultTimes())

        assertEquals(Duration.ofMinutes(30), yearSummary.totalBankBalance)
        assertEquals(Duration.ofMinutes(60), yearSummary.totalPositiveOvertime)
        assertEquals(Duration.ofMinutes(30), yearSummary.totalNegativeDeficit)
    }

    @Test
    fun ignoreAutoHolidayRestoresNormalWorkdayRequirement() {
        // Julho/2026 sem override tem 22 dias úteis (09/07 feriado SP).
        val baseSummary = TimeUtils.computeMonthSummary(MonthRecord(2026, 7), DefaultTimes())
        assertEquals(22, baseSummary.requiredWorkdays)
        assertEquals(1, baseSummary.holidaysCount)

        // Removendo o feriado automático de 09/07, passa a 23 dias úteis e 0 feriados.
        val overrideMonth = MonthRecord(
            year = 2026,
            month = 7,
            days = listOf(
                DayRecord(
                    day = 9,
                    entrada = "08:00",
                    almocoInicio = "11:00",
                    almocoFim = "12:00",
                    saida = "17:00",
                    type = DayType.NORMAL,
                    ignoreAutoHoliday = true
                )
            )
        )
        val summaryWithOverride = TimeUtils.computeMonthSummary(overrideMonth, DefaultTimes())
        assertEquals(23, summaryWithOverride.requiredWorkdays)
        assertEquals(0, summaryWithOverride.holidaysCount)
        assertEquals(Duration.ZERO, summaryWithOverride.overtimeBankDelta)
    }

    @Test
    fun cloudDayTypeCodecRoundTripsAllVariants() {
        assertEquals("NORMAL_NO_HOLIDAY", CloudDayTypeCodec.encode(DayType.NORMAL, ignoreAutoHoliday = true))
        assertEquals(DayType.NORMAL to true, CloudDayTypeCodec.decode("NORMAL_NO_HOLIDAY"))

        for (dayType in DayType.entries) {
            val encoded = CloudDayTypeCodec.encode(dayType, ignoreAutoHoliday = false)
            assertEquals(dayType.name, encoded)
            assertEquals(dayType to false, CloudDayTypeCodec.decode(encoded))
        }
    }

    @Test
    fun quadrimestralOvertimeCyclesHandleBoundariesAndYearRollover() {
        val janCycle = TimeUtils.overtimeCycleForDate(LocalDate.of(2026, 1, 31))
        assertEquals("2025-10", janCycle.id)
        assertEquals(LocalDate.of(2025, 10, 1), janCycle.startDate)
        assertEquals(LocalDate.of(2026, 1, 31), janCycle.endDate)
        assertEquals(LocalDate.of(2026, 2, 1), janCycle.nextResetDate)

        val febCycle = TimeUtils.overtimeCycleForDate(LocalDate.of(2026, 2, 1))
        assertEquals("2026-02", febCycle.id)
        assertEquals(LocalDate.of(2026, 5, 31), febCycle.endDate)
        assertEquals(LocalDate.of(2026, 6, 1), febCycle.nextResetDate)

        assertEquals("2026-02", TimeUtils.overtimeCycleForDate(LocalDate.of(2026, 5, 31)).id)
        val junCycle = TimeUtils.overtimeCycleForDate(LocalDate.of(2026, 6, 1))
        assertEquals("2026-06", junCycle.id)
        assertEquals(LocalDate.of(2026, 9, 30), junCycle.endDate)
        assertEquals(LocalDate.of(2026, 10, 1), junCycle.nextResetDate)

        assertEquals("2026-06", TimeUtils.overtimeCycleForDate(LocalDate.of(2026, 9, 30)).id)
        val octCycle = TimeUtils.overtimeCycleForDate(LocalDate.of(2026, 10, 1))
        assertEquals("2026-10", octCycle.id)
        assertEquals(LocalDate.of(2027, 1, 31), octCycle.endDate)
        assertEquals(LocalDate.of(2027, 2, 1), octCycle.nextResetDate)

        assertEquals(listOf("2026-02", "2026-06", "2026-10"), TimeUtils.overtimeCyclesForYear(2026).map { it.id })

        val oct = MonthRecord(2026, 10, listOf(DayRecord(1, "08:00", "11:00", "12:00", "18:30"))) // +1:30
        val jan = MonthRecord(2027, 1, listOf(DayRecord(4, "08:00", "11:00", "12:00", "17:30")))  // +0:30
        val lookup: (YearMonth) -> MonthRecord? = { ym ->
            when {
                ym.year == 2026 && ym.monthValue == 10 -> oct
                ym.year == 2027 && ym.monthValue == 1 -> jan
                else -> null
            }
        }

        val active = TimeUtils.computeOvertimeCycleSummary(
            octCycle, lookup, DefaultTimes(), emptyList(), LocalDate.of(2027, 1, 20)
        )
        assertEquals(OvertimeCycleStatus.ACTIVE, active.status)
        assertEquals(Duration.ofMinutes(120), active.totalBankBalance)
        assertEquals(11, active.daysRemaining)
        assertTrue(active.isClosingSoon)
        assertFalse(active.isClosingDay)

        val closingDay = TimeUtils.computeOvertimeCycleSummary(
            octCycle, lookup, DefaultTimes(), emptyList(), LocalDate.of(2027, 1, 31)
        )
        assertEquals(0, closingDay.daysRemaining)
        assertTrue(closingDay.isClosingDay)

        val resetDay = TimeUtils.computeOvertimeCycleSummary(
            octCycle, lookup, DefaultTimes(), emptyList(), LocalDate.of(2026, 10, 1)
        )
        assertTrue(resetDay.isResetDay)

        val closed = TimeUtils.computeOvertimeCycleSummary(
            octCycle, lookup, DefaultTimes(), emptyList(), LocalDate.of(2027, 2, 1)
        )
        assertEquals(OvertimeCycleStatus.CLOSED, closed.status)
        assertEquals(0, closed.daysRemaining)
    }
}
