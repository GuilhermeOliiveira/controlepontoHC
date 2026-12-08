package com.example.meuprojeto

import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.DayType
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

class XlsxExporterTest {
    @Test
    fun exportProducesValidOpcZipWithSharedStringsVacationsZeroedAndHolidayOverrides() {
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
                ),
                // Dia 10 está em período de férias E tinha horários lançados -> deve zerar horas e exibir "Férias"
                DayRecord(
                    day = 10,
                    entrada = "08:00",
                    almocoInicio = "11:00",
                    almocoFim = "12:00",
                    saida = "17:00"
                ),
                // Dia 15 marcado manualmente como DayType.FERIAS com horários -> deve zerar horas e exibir "Férias"
                DayRecord(
                    day = 15,
                    entrada = "09:00",
                    almocoInicio = "12:00",
                    almocoFim = "13:00",
                    saida = "18:00",
                    type = DayType.FERIAS
                ),
                // Dia 25 (Natal) removido manualmente via ignoreAutoHoliday -> G33 deve ficar vazio
                DayRecord(
                    day = 25,
                    type = DayType.NORMAL,
                    ignoreAutoHoliday = true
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

        // Valida com ZipFile (leitura aleatória do Central Directory)
        ZipFile(sampleOut).use { zf ->
            val entries = zf.entries().toList()
            assertFalse(entries.any { it.name == "xl/metadata" })
            assertTrue(entries.any { it.name == "xl/worksheets/sheet1.xml" })
        }

        // Verifica nos headers ZIP binários que NENHUMA entrada usa bit 3 (Data Descriptor)
        assertAllLocalHeadersWithoutDataDescriptor(outBytes)

        val templateEntries = readZipEntries(templateFile.readBytes())
        val exportedEntries = readZipEntries(outBytes)

        val expectedNames = templateEntries.map { it.first }.filterNot { it == "xl/metadata" }
        assertEquals(
            "Ordem e conjunto de entradas do ZIP devem corresponder ao template sem xl/metadata",
            expectedNames,
            exportedEntries.map { it.first }
        )

        val templateMap = templateEntries.toMap()
        val exportedMap = exportedEntries.toMap()
        val untouchedExclusions = setOf(
            "xl/worksheets/sheet1.xml",
            "xl/workbook.xml",
            "xl/sharedStrings.xml",
            "xl/_rels/workbook.xml.rels",
            "[Content_Types].xml"
        )

        for ((name, origBytes) in templateEntries) {
            if (name != "xl/metadata" && name !in untouchedExclusions) {
                assertArrayEquals("Entrada $name foi alterada indevidamente", origBytes, exportedMap[name])
            }
        }

        val sheetXml = exportedMap.getValue("xl/worksheets/sheet1.xml").toString(Charsets.UTF_8)
        val workbookXml = exportedMap.getValue("xl/workbook.xml").toString(Charsets.UTF_8)
        val sharedStringsXml = exportedMap.getValue("xl/sharedStrings.xml").toString(Charsets.UTF_8)
        val relsXml = exportedMap.getValue("xl/_rels/workbook.xml.rels").toString(Charsets.UTF_8)
        val contentTypesXml = exportedMap.getValue("[Content_Types].xml").toString(Charsets.UTF_8)

        assertTrue(sheetXml.contains("""<c r="D6" s="5"><v>46357.0</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="B9" s="8"><v>0.3333"""))
        assertTrue(sheetXml.contains("""<c r="B10" s="8"/>"""))
        assertTrue(sheetXml.contains("""<f t="shared" ref="F9:F39" si="1">(E9-B9)-(D9-C9)</f>"""))
        assertFalse(sheetXml.contains("""t="inlineStr""""))

        // Dia 10 (linha 18) e dia 15 (linha 23) em férias: horas zeradas/vazias e apenas dia 1 (8h = 0.33333...) no total F40
        assertTrue(sheetXml.contains("""<c r="B18" s="8"/>"""))
        assertTrue(sheetXml.contains("""<c r="E18" s="8"/>"""))
        assertTrue(sheetXml.contains("""<c r="F18" s="9"><f t="shared" si="1"/><v>0</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="B23" s="8"/>"""))
        assertTrue(sheetXml.contains("""<c r="F23" s="9"><f t="shared" si="1"/><v>0</v></c>"""))
        assertTrue(sheetXml.contains("""<c r="F40" s="18"><f>SUM(F9:F39)</f><v>0.3333333333333333</v></c>"""))

        // Verifica sharedStrings e resolução da coluna G
        val sharedStrings = Regex("""<si\b[^>]*>.*?</si>""", setOf(RegexOption.DOT_MATCHES_ALL))
            .findAll(sharedStringsXml)
            .map { siMatch ->
                Regex("""<t\b[^>]*>(.*?)</t>""", setOf(RegexOption.DOT_MATCHES_ALL))
                    .findAll(siMatch.value)
                    .joinToString("") { it.groupValues[1] }
            }.toList()

        fun resolveCellString(ref: String): String? {
            val match = Regex("""<c r="$ref"([^>]*)(?:/>|>(.*?)</c>)""", setOf(RegexOption.DOT_MATCHES_ALL))
                .find(sheetXml) ?: return null
            if (!match.groupValues[1].contains("""t="s"""")) return null
            val idxMatch = Regex("""<v>(\d+)</v>""").find(match.groupValues[2]) ?: return null
            return sharedStrings[idxMatch.groupValues[1].toInt()]
        }

        assertEquals("Atestado &amp; teste", resolveCellString("G10"))
        assertEquals(null, resolveCellString("G11"))
        assertEquals("Férias", resolveCellString("G18"))
        assertEquals("Férias", resolveCellString("G19"))
        assertEquals("Férias", resolveCellString("G23"))
        // Dia 25 (linha 33) teve feriado removido manualmente -> G33 vazio
        assertEquals(null, resolveCellString("G33"))

        val totalRefsInSheet = Regex("""<c\b[^>]*\bt="s"""").findAll(sheetXml).count()
        assertTrue(sharedStringsXml.contains("""count="$totalRefsInSheet""""))
        assertTrue(sharedStringsXml.contains("""uniqueCount="${sharedStrings.size}""""))

        assertTrue(workbookXml.contains("""<calcPr fullCalcOnLoad="1"/>"""))
        assertFalse(workbookXml.contains("GoogleSheetsCustomDataVersion2"))
        assertFalse(workbookXml.contains("<extLst>"))
        assertFalse(relsXml.contains("""Target="metadata""""))
        assertFalse(contentTypesXml.contains("""PartName="/xl/metadata""""))
        assertTrue(templateMap.containsKey("xl/media/image1.png"))
    }

    @Test
    fun exportWritesEmployeeNameAndFormattedCpfAndClearsCpfWhenBlank() {
        val templateFile = File("src/main/assets/planilha_template.xlsx")
        assertTrue(templateFile.exists())
        val month = MonthRecord(year = 2026, month = 12, days = emptyList())

        fun extractSharedStringForCell(bytes: ByteArray, ref: String): String? {
            val map = readZipEntries(bytes).toMap()
            val sheetXml = map.getValue("xl/worksheets/sheet1.xml").toString(Charsets.UTF_8)
            val sharedStringsXml = map.getValue("xl/sharedStrings.xml").toString(Charsets.UTF_8)
            val sharedStrings = Regex("""<si\b[^>]*>.*?</si>""", setOf(RegexOption.DOT_MATCHES_ALL))
                .findAll(sharedStringsXml)
                .map { siMatch ->
                    Regex("""<t\b[^>]*>(.*?)</t>""", setOf(RegexOption.DOT_MATCHES_ALL))
                        .findAll(siMatch.value)
                        .joinToString("") { it.groupValues[1] }
                }.toList()

            val match = Regex("""<c r="$ref"([^>]*)(?:/>|>(.*?)</c>)""", setOf(RegexOption.DOT_MATCHES_ALL))
                .find(sheetXml) ?: return null
            if (!match.groupValues[1].contains("""t="s"""")) return null
            val idxMatch = Regex("""<v>(\d+)</v>""").find(match.groupValues[2]) ?: return null
            return sharedStrings[idxMatch.groupValues[1].toInt()]
        }

        val withCpfBytes = ByteArrayOutputStream().use { baos ->
            templateFile.inputStream().use { input ->
                XlsxExporter.export(
                    template = input,
                    output = baos,
                    month = month,
                    employeeName = "Guilherme Oliveira",
                    employeeCpf = "12345678901"
                )
            }
            baos.toByteArray()
        }
        assertEquals("Guilherme Oliveira", extractSharedStringForCell(withCpfBytes, "D4"))
        assertEquals("123.456.789-01", extractSharedStringForCell(withCpfBytes, "D5"))

        val withoutCpfBytes = ByteArrayOutputStream().use { baos ->
            templateFile.inputStream().use { input ->
                XlsxExporter.export(
                    template = input,
                    output = baos,
                    month = month,
                    employeeName = "Maria Silva",
                    employeeCpf = ""
                )
            }
            baos.toByteArray()
        }
        assertEquals("Maria Silva", extractSharedStringForCell(withoutCpfBytes, "D4"))
        assertEquals(null, extractSharedStringForCell(withoutCpfBytes, "D5"))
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

    private fun assertAllLocalHeadersWithoutDataDescriptor(zipBytes: ByteArray) {
        val buf = ByteBuffer.wrap(zipBytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 0
        var count = 0
        while (pos + 4 <= zipBytes.size) {
            val sig = buf.getInt(pos)
            if (sig != 0x04034b50) break
            val flags = buf.getShort(pos + 6).toInt() and 0xFFFF
            val compSize = buf.getInt(pos + 18).toLong() and 0xFFFFFFFFL
            val nameLen = buf.getShort(pos + 26).toInt() and 0xFFFF
            val extraLen = buf.getShort(pos + 28).toInt() and 0xFFFF
            assertEquals("Data descriptor (bit 3) não deve estar ativo no Local File Header", 0, flags and 0x0008)
            assertTrue("Tamanho comprimido deve estar no Local File Header", compSize > 0L)
            pos += 30 + nameLen + extraLen + compSize.toInt()
            count++
        }
        assertTrue("Pelo menos uma entrada ZIP deve ser verificada", count >= 10)
    }
}
