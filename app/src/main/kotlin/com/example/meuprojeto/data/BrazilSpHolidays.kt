package com.example.meuprojeto.data

import java.time.LocalDate
import java.time.YearMonth

enum class HolidayScope(val label: String) {
    NACIONAL("Nacional"),
    ESTADUAL_SP("Estadual SP"),
    MUNICIPAL_SP("Municipal SP"),
    FACULTATIVO("Ponto Facultativo")
}

data class Holiday(
    val date: LocalDate,
    val name: String,
    val scope: HolidayScope
)

/**
 * Calendário dinâmico de feriados nacionais do Brasil + Estado e Cidade de São Paulo.
 * Calcula feriados móveis (Carnaval, Sexta-Feira Santa e Corpus Christi) via algoritmo de Páscoa Gregoriana.
 */
object BrazilSpHolidays {

    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    fun holidaysForYear(year: Int): List<Holiday> {
        val easter = easterSunday(year)
        return listOf(
            Holiday(LocalDate.of(year, 1, 1), "Confraternização Universal", HolidayScope.NACIONAL),
            Holiday(LocalDate.of(year, 1, 25), "Aniversário de São Paulo", HolidayScope.MUNICIPAL_SP),
            Holiday(easter.minusDays(48), "Carnaval (Segunda-feira)", HolidayScope.FACULTATIVO),
            Holiday(easter.minusDays(47), "Carnaval (Terça-feira)", HolidayScope.FACULTATIVO),
            Holiday(easter.minusDays(2), "Sexta-Feira Santa", HolidayScope.NACIONAL),
            Holiday(LocalDate.of(year, 4, 21), "Tiradentes", HolidayScope.NACIONAL),
            Holiday(LocalDate.of(year, 5, 1), "Dia do Trabalho", HolidayScope.NACIONAL),
            Holiday(easter.plusDays(60), "Corpus Christi", HolidayScope.MUNICIPAL_SP),
            Holiday(LocalDate.of(year, 7, 9), "Revolução Constitucionalista", HolidayScope.ESTADUAL_SP),
            Holiday(LocalDate.of(year, 9, 7), "Independência do Brasil", HolidayScope.NACIONAL),
            Holiday(LocalDate.of(year, 10, 12), "Nossa Senhora Aparecida", HolidayScope.NACIONAL),
            Holiday(LocalDate.of(year, 11, 2), "Finados", HolidayScope.NACIONAL),
            Holiday(LocalDate.of(year, 11, 15), "Proclamação da República", HolidayScope.NACIONAL),
            Holiday(LocalDate.of(year, 11, 20), "Dia da Consciência Negra", HolidayScope.NACIONAL),
            Holiday(LocalDate.of(year, 12, 25), "Natal", HolidayScope.NACIONAL)
        ).sortedBy { it.date }
    }

    fun holidaysForMonth(ym: YearMonth): Map<Int, Holiday> {
        return holidaysForYear(ym.year)
            .filter { it.date.monthValue == ym.monthValue }
            .associateBy { it.date.dayOfMonth }
    }

    fun holidayOn(date: LocalDate): Holiday? {
        return holidaysForYear(date.year).find { it.date == date }
    }
}
