package com.example.meuprojeto

import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.MonthRecord
import com.example.meuprojeto.data.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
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
    fun formatDurationSupportsMoreThan24Hours() {
        val duration = Duration.ofHours(152).plusMinutes(30)
        assertEquals("152:30", TimeUtils.formatDuration(duration))
    }

    @Test
    fun totalMonthSumsValidDays() {
        val month = MonthRecord(
            year = 2026,
            month = 12,
            days = listOf(
                DayRecord(1, "08:00", "11:00", "12:00", "17:00"),
                DayRecord(2, "08:00", "11:00", "12:00", "16:30")
            )
        )
        assertEquals("15:30", TimeUtils.formatDuration(TimeUtils.totalMonth(month)))
    }
}
