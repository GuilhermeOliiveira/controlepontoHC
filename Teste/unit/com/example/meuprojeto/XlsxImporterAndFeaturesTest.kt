package com.example.meuprojeto

import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.VacationPeriod
import com.example.meuprojeto.data.XlsxImporter
import com.example.meuprojeto.notifications.PontoReminderScheduler
import com.example.meuprojeto.updates.AppUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class XlsxImporterAndFeaturesTest {

    private fun locateSampleXlsx(): File {
        val candidates = listOf(
            File("Planilha de Horas 11.xlsx"),
            File("../Planilha de Horas 11.xlsx"),
            File("c:/Projetos/MeuProjeto/Planilha de Horas 11.xlsx")
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun parsesPlanilhaDeHorasXlsxRegardlessOfFileName() {
        val bytes = locateSampleXlsx().readBytes()
        assertTrue(XlsxImporter.isZipBytes(bytes))
        assertFalse(XlsxImporter.isZipBytes("Data;Hora\n01/11/2026;08:00".toByteArray()))

        val preview = XlsxImporter.parse(bytes, "Minha_Planilha_Qualquer_Nome.xlsx")
        assertEquals(1, preview.months.size)

        val nov = preview.months.first()
        assertEquals(2026, nov.year)
        assertEquals(11, nov.month)

        val day2 = nov.days.firstOrNull { it.day == 2 }
        assertNotNull(day2)
        assertEquals("07:32", day2?.entrada)
        assertEquals("11:00", day2?.almocoInicio)
        assertEquals("12:00", day2?.almocoFim)
        assertEquals("16:00", day2?.saida)
        assertEquals(DayType.NORMAL, day2?.type)

        val day3 = nov.days.firstOrNull { it.day == 3 }
        assertEquals(DayType.ATESTADO, day3?.type)
        assertEquals("Atestado", day3?.observacao)

        val day20 = nov.days.firstOrNull { it.day == 20 }
        assertEquals(DayType.FERIADO, day20?.type)
    }

    @Test
    fun computesReminderTimeFiveMinutesBeforeAndSkipsNonWorkingDays() {
        assertEquals(LocalTime.of(7, 55), PontoReminderScheduler.computeReminderTime("08:00"))
        assertEquals(LocalTime.of(16, 55), PontoReminderScheduler.computeReminderTime("17:00"))
        assertEquals(LocalTime.of(23, 58), PontoReminderScheduler.computeReminderTime("00:03"))

        // 2026-12-04 (sexta) às 08:00 -> próximo lembrete das 07:55 pula sábado (05) e domingo (06) para segunda (07)
        val fridayMorning = LocalDateTime.of(2026, 12, 4, 8, 0)
        val nextAfterWeekend = PontoReminderScheduler.computeNextTriggerDateTime(
            now = fridayMorning,
            reminderTime = LocalTime.of(7, 55)
        )
        assertEquals(LocalDate.of(2026, 12, 7), nextAfterWeekend.toLocalDate())

        // Pulando férias de 07 a 09 -> vai para quinta 10/12
        val vacations = listOf(VacationPeriod(id = "v1", startDate = "2026-12-07", endDate = "2026-12-09"))
        val nextAfterVacation = PontoReminderScheduler.computeNextTriggerDateTime(
            now = fridayMorning,
            reminderTime = LocalTime.of(7, 55),
            vacations = vacations
        )
        assertEquals(LocalDate.of(2026, 12, 10), nextAfterVacation.toLocalDate())
    }

    @Test
    fun appUpdateCheckerValidatesManifestAndHttpsVersion() {
        val raw = """
            {
              "versionCode": 4,
              "versionName": "2.2.0",
              "apkUrl": "https://controlepontohc.web.app/updates/ControlePontoHC.apk",
              "releaseNotes": "Melhorias gerais"
            }
        """.trimIndent()
        val parsed = AppUpdateChecker.parseManifest(raw)
        assertNotNull(parsed)
        assertTrue(AppUpdateChecker.isUpdateAvailable(3, parsed!!))
        assertFalse(AppUpdateChecker.isUpdateAvailable(4, parsed))
        assertFalse(AppUpdateChecker.isUpdateAvailable(5, parsed))

        val insecure = parsed.copy(apkUrl = "http://controlepontohc.web.app/updates/ControlePontoHC.apk")
        assertFalse(AppUpdateChecker.isUpdateAvailable(3, insecure))
    }

    @Test
    fun appUpdateCheckerValidatesSupabaseUrlHtmlResponseAndFailureMessages() {
        val raw = """
            {
              "versionCode": 4,
              "versionName": "2.2.0",
              "apkUrl": "https://zzwaxlawfoepvhnqhqul.supabase.co/storage/v1/object/public/app-updates/ControlePontoHC.apk?v=2.2.0",
              "releaseNotes": "OTA Supabase"
            }
        """.trimIndent()
        val parsed = AppUpdateChecker.parseManifest(raw)
        assertNotNull(parsed)
        assertTrue(AppUpdateChecker.isUpdateAvailable(3, parsed!!))

        assertTrue(AppUpdateChecker.isHtmlContentType("text/html; charset=utf-8"))
        assertFalse(AppUpdateChecker.isHtmlContentType("application/vnd.android.package-archive"))

        val notFound = AppUpdateChecker.describeDownloadFailure(404)
        assertTrue(notFound.contains("404"))

        val forbidden = AppUpdateChecker.describeDownloadFailure(403)
        assertTrue(forbidden.contains("403"))

        val noSpace = AppUpdateChecker.describeDownloadFailure(1006)
        assertTrue(noSpace.contains("Espaço insuficiente", ignoreCase = true))
    }
}
