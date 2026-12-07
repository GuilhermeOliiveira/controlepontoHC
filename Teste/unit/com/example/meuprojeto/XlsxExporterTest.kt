package com.example.meuprojeto

import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.MonthRecord
import com.example.meuprojeto.data.VacationPeriod
import com.example.meuprojeto.data.XlsxExporter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class XlsxExporterTest {
    @Test
    fun exportPreservesTemplateStructureAndUpdatesMonthAndHours() {
        val templateFile = File("src/main/assets/planilha_template.xlsx")
        assertTrue("Template não encontrado em ${templateFile.absolutePath}", templateFile.exists())

        val month = MonthRecord(
            year = 2026,
            month = 12,
            days = listOf(
                DayRecord(
                    day = 1,
                    entrada = "08:00",
                    almocoInicio = "11:00",
                    almocoFim = "12:00",
                    saida = "17:00"
                ),
                DayRecord(
                    day = 2,
                    observacao = "Atestado & teste"
                )
            )
        )

        val vacations = listOf(
            VacationPeriod(id = "v1", startDate = "2026-12-10", endDate = "2026-12-11")
        )

        val outBytes = ByteArrayOutputStream().use { baos ->
            templateFile.inputStream().use { input ->
                XlsxExporter.export(input, baos, month, vacations)
            }
            baos.toByteArray()
        }

        val sampleOut = File("../Teste/saida_exemplo.xlsx")
        sampleOut.parentFile?.mkdirs()
        sampleOut.writeBytes(outBytes)

        val templateEntries = readZipEntries(templateFile.readBytes())
        val exportedEntries = readZipEntries(outBytes)

        assertEquals(
            "Ordem e conjunto de entradas do ZIP devem ser idênticos",
            templateEntries.map { it.first },
            exportedEntries.map { it.first }
        )

        val templateMap = templateEntries.toMap()
        val exportedMap = exportedEntries.toMap()

        for ((name, origBytes) in templateEntries) {
            if (name != "xl/worksheets/sheet1.xml" && name != "xl/workbook.xml") {
                assertArrayEquals("Entrada $name foi alterada indevidamente", origBytes, exportedMap[name])
            }
        }

        val sheetXml = exportedMap.getValue("xl/worksheets/sheet1.xml").toString(Charsets.UTF_8)
        val workbookXml = exportedMap.getValue("xl/workbook.xml").toString(Charsets.UTF_8)

        assertTrue(sheetXml.contains("""<c r="D6" s="5"><v>46357.0</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="B9" s="8"><v>0.3333"""))
        assertTrue(sheetXml.contains("""<c r="B10" s="8"/>"""))
        assertTrue(sheetXml.contains("""<f t="shared" ref="F9:F39" si="1">(E9-B9)-(D9-C9)</f>"""))
        assertTrue(sheetXml.contains("""<c r="G10" s="10" t="inlineStr"><is><t>Atestado &amp; teste</t></is></c>"""))
        assertTrue(sheetXml.contains("""<c r="G11" s="11"/>"""))
        assertFalse(sheetXml.contains("""<c r="G11" s="11" t="s">"""))
        // Dia 10 (linha 18) está dentro de período de férias -> "Férias" automático
        assertTrue(sheetXml.contains("""<c r="G18" s="12" t="inlineStr"><is><t>Férias</t></is></c>"""))
        // Dia 25/12 (linha 33) é feriado nacional -> "Natal" automático na coluna G
        assertTrue(sheetXml.contains("""<c r="G33" s="10" t="inlineStr"><is><t>Natal</t></is></c>"""))
        assertTrue(sheetXml.contains("""<c r="C4" s="3" t="s"><v>1</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="D4" s="3" t="s"><v>2</v></c>"""))
        assertTrue(sheetXml.contains("""<mergeCells count="6">"""))
        assertTrue(workbookXml.contains("""<calcPr fullCalcOnLoad="1"/>"""))
        assertTrue(templateMap.containsKey("xl/media/image1.png"))
    }

    private fun readZipEntries(bytes: ByteArray): List<Pair<String, ByteArray>> {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries += entry.name to zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return entries
    }
}
