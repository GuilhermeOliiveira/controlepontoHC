package com.example.meuprojeto

import com.example.meuprojeto.data.BrazilSpHolidays
import com.example.meuprojeto.data.HolidayScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BrazilSpHolidaysTest {
    @Test
    fun easterSundayMatchesKnownYears() {
        assertEquals(LocalDate.of(2026, 4, 5), BrazilSpHolidays.easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), BrazilSpHolidays.easterSunday(2027))
    }

    @Test
    fun includesNationalAndSaoPauloHolidays() {
        val spBirthday = BrazilSpHolidays.holidayOn(LocalDate.of(2026, 1, 25))
        assertNotNull(spBirthday)
        assertEquals(HolidayScope.MUNICIPAL_SP, spBirthday!!.scope)

        val spRevolution = BrazilSpHolidays.holidayOn(LocalDate.of(2026, 7, 9))
        assertNotNull(spRevolution)
        assertEquals(HolidayScope.ESTADUAL_SP, spRevolution!!.scope)

        val conscienciaNegra = BrazilSpHolidays.holidayOn(LocalDate.of(2026, 11, 20))
        assertNotNull(conscienciaNegra)
        assertEquals(HolidayScope.NACIONAL, conscienciaNegra!!.scope)

        // Sexta-Feira Santa 2026 = 03/04/2026; Corpus Christi 2026 = 04/06/2026
        assertNotNull(BrazilSpHolidays.holidayOn(LocalDate.of(2026, 4, 3)))
        assertNotNull(BrazilSpHolidays.holidayOn(LocalDate.of(2026, 6, 4)))

        assertNull(BrazilSpHolidays.holidayOn(LocalDate.of(2026, 8, 12)))
    }

    @Test
    fun holidaysForMonthReturnsExpectedMap() {
        val nov2026 = BrazilSpHolidays.holidaysForMonth(YearMonth.of(2026, 11))
        assertEquals(setOf(2, 15, 20), nov2026.keys)
    }
}
