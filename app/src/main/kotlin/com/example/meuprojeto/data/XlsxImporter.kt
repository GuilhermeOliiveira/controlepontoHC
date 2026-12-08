package com.example.meuprojeto.data

import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.time.YearMonth
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

data class XlsxImportedMonth(
    val year: Int,
    val month: Int,
    val sheetName: String,
    val days: List<DayRecord>
)

data class XlsxImportPreview(
    val fileName: String,
    val months: List<XlsxImportedMonth>,
    val totalDaysCount: Int,
    val workedDaysCount: Int,
    val excusedOrHolidayCount: Int
)

/**
 * Importador da planilha oficial de horas (.xlsx) sem dependências externas.
 *
 * Aceita qualquer nome de arquivo `.xlsx` no formato "Planilha de Horas",
 * extraindo automaticamente o mês/ano de referência (`D6` ou fallback), horários
 * (`B..E`), observações (`G`) e classificando dias sem batida (Atestado, Férias, Folga, Feriado).
 */
object XlsxImporter {
    private data class RawCell(
        val type: String,
        val v: String?,
        val inlineText: String?
    )

    private val siRegex = Regex("""<si\b[^>]*>([\s\S]*?)</si>""")
    private val tRegex = Regex("""<t\b[^>]*>([\s\S]*?)</t>""")
    private val relRegex = Regex("""<Relationship\b([^>]*)/?>""")
    private val sheetTagRegex = Regex("""<sheet\b([^>]*)/?>""")
    private val cellRegex = Regex("""<c\b([^>]*?)(?:/>|>([\s\S]*?)</c>)""")
    private val sheetFileRegex = Regex("""^xl/worksheets/sheet(\d+)\.xml$""", RegexOption.IGNORE_CASE)
    private val vTagRegex = Regex("""<v>([\s\S]*?)</v>""")
    private val refAttrRegex = Regex("""\br="([A-Z]+\d+)"""")
    private val typeAttrRegex = Regex("""\bt="([^"]+)"""")
    private val colARegex = Regex("""^A(\d+)$""")
    private val isoYmRegex = Regex("""^(\d{4})[-/](\d{1,2})(?:[-/]\d{1,2})?$""")
    private val brYmRegex = Regex("""^(?:\d{1,2}/)?(\d{1,2})/(\d{4})$""")
    private val ptMonthYearRegex = Regex("""^([a-zA-ZçÇ]+)\s*[/\- ]\s*(\d{2,4})$""")
    private val hhmmRegex = Regex("""^(\d{1,2}):(\d{2})(?::\d{2})?$""")

    private val ptMonths = mapOf(
        "jan" to 1, "janeiro" to 1,
        "fev" to 2, "fevereiro" to 2,
        "mar" to 3, "marco" to 3, "março" to 3,
        "abr" to 4, "abril" to 4,
        "mai" to 5, "maio" to 5,
        "jun" to 6, "junho" to 6,
        "jul" to 7, "julho" to 7,
        "ago" to 8, "agosto" to 8,
        "set" to 9, "setembro" to 9,
        "out" to 10, "outubro" to 10,
        "nov" to 11, "novembro" to 11,
        "dez" to 12, "dezembro" to 12
    )

    private val excelEpoch = LocalDate.of(1899, 12, 30)

    fun isZipBytes(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()
    }

    fun parse(
        bytes: ByteArray,
        fileName: String,
        fallbackYearMonth: YearMonth? = null
    ): XlsxImportPreview {
        if (!isZipBytes(bytes)) {
            error("O arquivo selecionado não é uma planilha .xlsx válida.")
        }

        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]
            ?.toString(Charsets.UTF_8)
            ?.let(::parseSharedStrings)
            ?: emptyList()

        val sheetNames = parseWorkbookSheetNames(entries)
        val sheetPaths = entries.keys
            .filter { sheetFileRegex.matches(it) }
            .sortedBy { path ->
                sheetFileRegex.matchEntire(path)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            }

        if (sheetPaths.isEmpty()) {
            error("Nenhuma aba de planilha encontrada no arquivo .xlsx.")
        }

        val importedMonths = mutableListOf<XlsxImportedMonth>()

        for (path in sheetPaths) {
            val xml = entries[path]?.toString(Charsets.UTF_8) ?: continue
            val cells = parseSheetCells(xml)
            val sheetName = sheetNames[path] ?: "Planilha"

            val hasExpectedHeader =
                cellText(cells["A8"], sharedStrings).trim().equals("dia", ignoreCase = true) &&
                    cellText(cells["B8"], sharedStrings).trim().lowercase().contains("entrada")

            val refYm = (parseReferenceYearMonth(cells["D6"], sharedStrings)
                ?: if (hasExpectedHeader) fallbackYearMonth else null)
                ?: continue

            val maxDay = refYm.lengthOfMonth()
            val autoHolidayDays = BrazilSpHolidays.holidaysForMonth(refYm).keys
            val daysByNum = LinkedHashMap<Int, DayRecord>()

            for ((ref, cell) in cells) {
                val colMatch = colARegex.matchEntire(ref) ?: continue
                val row = colMatch.groupValues[1].toIntOrNull() ?: continue
                if (row < 9) continue

                val dayDouble = cellText(cell, sharedStrings).trim().toDoubleOrNull() ?: continue
                val dayNum = dayDouble.roundToInt()
                if (dayNum < 1 || dayNum > maxDay) continue

                val entrada = parseCellTime(cells["B$row"], sharedStrings)
                val almocoInicio = parseCellTime(cells["C$row"], sharedStrings)
                val almocoFim = parseCellTime(cells["D$row"], sharedStrings)
                val saida = parseCellTime(cells["E$row"], sharedStrings)
                val observacao = cellText(cells["G$row"], sharedStrings).trim()
                val type = inferDayType(dayNum, entrada, saida, observacao, autoHolidayDays)

                val hasContent = entrada != null ||
                    almocoInicio != null ||
                    almocoFim != null ||
                    saida != null ||
                    observacao.isNotEmpty() ||
                    type != DayType.NORMAL

                if (hasContent) {
                    daysByNum[dayNum] = DayRecord(
                        day = dayNum,
                        entrada = entrada,
                        almocoInicio = almocoInicio,
                        almocoFim = almocoFim,
                        saida = saida,
                        observacao = observacao,
                        type = type
                    )
                }
            }

            val days = daysByNum.values.sortedBy { it.day }
            if (days.isNotEmpty() || hasExpectedHeader) {
                importedMonths += XlsxImportedMonth(
                    year = refYm.year,
                    month = refYm.monthValue,
                    sheetName = sheetName,
                    days = days
                )
            }
        }

        if (importedMonths.isEmpty()) {
            error("Formato não reconhecido. Selecione uma planilha no modelo \"Planilha de Horas\" (.xlsx) ou um relatório de catraca (.csv).")
        }

        var totalDaysCount = 0
        var workedDaysCount = 0
        var excusedOrHolidayCount = 0
        for (m in importedMonths) {
            totalDaysCount += m.days.size
            for (d in m.days) {
                if (d.entrada != null || d.saida != null) workedDaysCount++
                if (d.type != DayType.NORMAL) excusedOrHolidayCount++
            }
        }

        return XlsxImportPreview(
            fileName = fileName,
            months = importedMonths,
            totalDaysCount = totalDaysCount,
            workedDaysCount = workedDaysCount,
            excusedOrHolidayCount = excusedOrHolidayCount
        )
    }

    private fun unescapeXml(text: String): String {
        return text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }

    private fun parseSharedStrings(xml: String): List<String> {
        val result = mutableListOf<String>()
        for (siMatch in siRegex.findAll(xml)) {
            val body = siMatch.groupValues[1]
            val combined = buildString {
                for (tMatch in tRegex.findAll(body)) {
                    append(unescapeXml(tMatch.groupValues[1]))
                }
            }
            result += combined
        }
        return result
    }

    private fun parseWorkbookSheetNames(entries: Map<String, ByteArray>): Map<String, String> {
        val wbXml = entries["xl/workbook.xml"]?.toString(Charsets.UTF_8) ?: return emptyMap()
        val ridToTarget = mutableMapOf<String, String>()
        entries["xl/_rels/workbook.xml.rels"]?.toString(Charsets.UTF_8)?.let { relXml ->
            val idRegex = Regex("""\bId="([^"]+)"""")
            val targetRegex = Regex("""\bTarget="([^"]+)"""")
            for (relMatch in relRegex.findAll(relXml)) {
                val attrs = relMatch.groupValues[1]
                val id = idRegex.find(attrs)?.groupValues?.get(1)
                val target = targetRegex.find(attrs)?.groupValues?.get(1)
                if (id != null && target != null) {
                    val clean = target.trimStart('/')
                    ridToTarget[id] = if (clean.startsWith("xl/")) clean else "xl/$clean"
                }
            }
        }

        val map = mutableMapOf<String, String>()
        val nameRegex = Regex("""\bname="([^"]+)"""")
        val ridAttrRegex = Regex("""\br:id="([^"]+)"""")
        var seq = 1
        for (sheetMatch in sheetTagRegex.findAll(wbXml)) {
            val attrs = sheetMatch.groupValues[1]
            val name = nameRegex.find(attrs)?.groupValues?.get(1)?.let(::unescapeXml) ?: "Planilha $seq"
            val rid = ridAttrRegex.find(attrs)?.groupValues?.get(1)
            val target = rid?.let { ridToTarget[it] } ?: "xl/worksheets/sheet$seq.xml"
            map[target] = name
            seq++
        }
        return map
    }

    private fun parseSheetCells(xml: String): Map<String, RawCell> {
        val cells = LinkedHashMap<String, RawCell>()
        for (m in cellRegex.findAll(xml)) {
            val attrs = m.groupValues[1]
            val body = m.groupValues[2]
            val ref = refAttrRegex.find(attrs)?.groupValues?.get(1) ?: continue
            val type = typeAttrRegex.find(attrs)?.groupValues?.get(1) ?: ""
            val v = vTagRegex.find(body)?.groupValues?.get(1)?.let(::unescapeXml)
            val inlineText = if (body.contains("<is")) {
                buildString {
                    for (tm in tRegex.findAll(body)) {
                        append(unescapeXml(tm.groupValues[1]))
                    }
                }
            } else {
                null
            }
            cells[ref] = RawCell(type = type, v = v, inlineText = inlineText)
        }
        return cells
    }

    private fun cellText(cell: RawCell?, sharedStrings: List<String>): String {
        if (cell == null) return ""
        return when (cell.type) {
            "s" -> {
                val idx = cell.v?.toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
            }
            "inlineStr" -> cell.inlineText ?: cell.v ?: ""
            "str" -> cell.v ?: cell.inlineText ?: ""
            else -> cell.v ?: cell.inlineText ?: ""
        }
    }

    private fun excelSerialToYearMonth(serial: Double): YearMonth? {
        if (!serial.isFinite() || serial < 20_000.0 || serial > 90_000.0) return null
        val dt = excelEpoch.plusDays(serial.roundToInt().toLong())
        return YearMonth.of(dt.year, dt.monthValue)
    }

    private fun parseReferenceYearMonth(cell: RawCell?, sharedStrings: List<String>): YearMonth? {
        if (cell == null) return null
        val text = cellText(cell, sharedStrings).trim()
        if (text.isEmpty()) return null

        if (cell.type !in setOf("s", "str", "inlineStr")) {
            text.toDoubleOrNull()?.let { serial ->
                excelSerialToYearMonth(serial)?.let { return it }
            }
        }

        isoYmRegex.matchEntire(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            if (y != null && mo != null && mo in 1..12) return YearMonth.of(y, mo)
        }

        brYmRegex.matchEntire(text)?.let { m ->
            val mo = m.groupValues[1].toIntOrNull()
            val y = m.groupValues[2].toIntOrNull()
            if (y != null && mo != null && mo in 1..12) return YearMonth.of(y, mo)
        }

        ptMonthYearRegex.matchEntire(text)?.let { m ->
            val mo = ptMonths[m.groupValues[1].lowercase()]
            var y = m.groupValues[2].toIntOrNull()
            if (mo != null && y != null) {
                if (y < 100) y += 2000
                if (y >= 2000) return YearMonth.of(y, mo)
            }
        }

        return text.toDoubleOrNull()?.let(::excelSerialToYearMonth)
    }

    private fun parseCellTime(cell: RawCell?, sharedStrings: List<String>): String? {
        if (cell == null) return null
        val text = cellText(cell, sharedStrings).trim()
        if (text.isEmpty()) return null

        if (cell.type in setOf("s", "str", "inlineStr")) {
            val m = hhmmRegex.matchEntire(text) ?: return null
            val hh = m.groupValues[1].toIntOrNull() ?: return null
            val mm = m.groupValues[2].toIntOrNull() ?: return null
            val candidate = "%02d:%02d".format(hh, mm)
            return if (TimeUtils.parse(candidate) != null) candidate else null
        }

        val num = text.toDoubleOrNull() ?: return null
        if (!num.isFinite() || num <= 0.0) return null
        val frac = if (num >= 1.0) num % 1.0 else num
        if (frac <= 0.0) return null
        val totalMinutes = (frac * 1440.0).roundToInt() % 1440
        val hh = totalMinutes / 60
        val mm = totalMinutes % 60
        return "%02d:%02d".format(hh, mm)
    }

    private fun inferDayType(
        day: Int,
        entrada: String?,
        saida: String?,
        observacao: String,
        autoHolidayDays: Set<Int>
    ): DayType {
        if (entrada != null || saida != null) return DayType.NORMAL
        val lower = observacao.trim().lowercase()
        if (lower.isEmpty()) return DayType.NORMAL
        return when {
            lower.startsWith("atestado") -> DayType.ATESTADO
            lower.startsWith("férias") || lower.startsWith("ferias") -> DayType.FERIAS
            lower.startsWith("folga") -> DayType.FOLGA
            lower.startsWith("feriado") || day in autoHolidayDays -> DayType.FERIADO
            else -> DayType.NORMAL
        }
    }
}
