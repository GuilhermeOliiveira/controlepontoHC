package com.example.meuprojeto.data

import java.io.InputStream
import java.io.OutputStream
import java.time.YearMonth
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exportador de planilhas `.xlsx` sem dependências externas (como Apache POI).
 *
 * Preserva integralmente o arquivo modelo (estilos, imagens, mesclagens, larguras e fórmulas),
 * realizando substituições pontuais apenas em `xl/worksheets/sheet1.xml` e `xl/workbook.xml`.
 */
object XlsxExporter {
    private val styleAttrRegex = Regex("""\bs="[^"]*"""")
    private val valueTagRegex = Regex("""<v>.*?</v>""", setOf(RegexOption.DOT_MATCHES_ALL))

    /**
     * Gera uma nova planilha `.xlsx` a partir de [template], preenchendo os dados de [month]
     * (incluindo feriados automáticos BR/SP e períodos de [vacations]) em [output].
     * O chamador é responsável por fechar os streams fornecidos.
     */
    fun export(
        template: InputStream,
        output: OutputStream,
        month: MonthRecord,
        vacations: List<VacationPeriod> = emptyList()
    ) {
        val zis = ZipInputStream(template)
        val zos = ZipOutputStream(output)
        var entry = zis.nextEntry
        while (entry != null) {
            zos.putNextEntry(ZipEntry(entry.name))
            when (entry.name) {
                "xl/worksheets/sheet1.xml" -> {
                    val xml = zis.readBytes().toString(Charsets.UTF_8)
                    val updated = updateSheetXml(xml, month, vacations)
                    zos.write(updated.toByteArray(Charsets.UTF_8))
                }
                "xl/workbook.xml" -> {
                    val xml = zis.readBytes().toString(Charsets.UTF_8)
                    val updated = updateWorkbookXml(xml)
                    zos.write(updated.toByteArray(Charsets.UTF_8))
                }
                else -> {
                    zis.copyTo(zos)
                }
            }
            zos.closeEntry()
            zis.closeEntry()
            entry = zis.nextEntry
        }
        zos.finish()
        zos.flush()
    }

    internal fun updateWorkbookXml(xml: String): String {
        // Garante o recálculo automático das fórmulas ao abrir a planilha no Excel ou LibreOffice
        return if (xml.contains("<calcPr/>")) {
            xml.replace("<calcPr/>", """<calcPr fullCalcOnLoad="1"/>""")
        } else {
            xml
        }
    }

    internal fun updateSheetXml(
        xml: String,
        month: MonthRecord,
        vacations: List<VacationPeriod> = emptyList()
    ): String {
        val ym = YearMonth.of(month.year, month.month)
        val daysInMonth = ym.lengthOfMonth()
        val byDay = month.days.associateBy { it.day }
        val autoHolidays = BrazilSpHolidays.holidaysForMonth(ym)

        var result = replaceCell(xml, "D6") { styleAttr, _ ->
            """<c r="D6"$styleAttr><v>${TimeUtils.excelSerial(ym)}</v></c>"""
        }

        var totalSecondsSum = 0L

        for (day in 1..31) {
            val row = day + 8
            val record = if (day <= daysInMonth) byDay[day] else null

            result = replaceTimeCell(result, "B$row", record?.entrada)
            result = replaceTimeCell(result, "C$row", record?.almocoInicio)
            result = replaceTimeCell(result, "D$row", record?.almocoFim)
            result = replaceTimeCell(result, "E$row", record?.saida)

            val dayDuration = record?.let { TimeUtils.totalDay(it) }
            val daySeconds = if (dayDuration != null && !dayDuration.isNegative) dayDuration.seconds else 0L
            totalSecondsSum += daySeconds
            val dayFractionStr = if (daySeconds > 0L) (daySeconds / 86400.0).toString() else "0"

            result = replaceFormulaValueCell(result, "F$row", dayFractionStr)

            val obs = if (day <= daysInMonth) {
                val date = ym.atDay(day)
                val autoHoliday = autoHolidays[day]
                val isVacationDay = vacations.any { it.contains(date) }
                val manualObs = record?.observacao?.trim().orEmpty()
                when {
                    manualObs.isNotEmpty() -> manualObs
                    record != null && record.type != DayType.NORMAL -> when (record.type) {
                        DayType.ATESTADO -> "Atestado"
                        DayType.FERIADO -> autoHoliday?.name ?: "Feriado"
                        DayType.FOLGA -> "Folga"
                        DayType.FERIAS -> "Férias"
                        DayType.NORMAL -> ""
                    }
                    isVacationDay -> "Férias"
                    autoHoliday != null -> autoHoliday.name
                    else -> ""
                }
            } else {
                ""
            }
            result = replaceCell(result, "G$row") { styleAttr, _ ->
                if (obs.isNotEmpty()) {
                    // Usa inlineStr para evitar modificações na tabela compartilhada sharedStrings.xml
                    """<c r="G$row"$styleAttr t="inlineStr"><is><t>${escapeXml(obs)}</t></is></c>"""
                } else {
                    """<c r="G$row"$styleAttr/>"""
                }
            }
        }

        val totalSumStr = if (totalSecondsSum > 0L) (totalSecondsSum / 86400.0).toString() else "0"
        result = replaceFormulaValueCell(result, "F40", totalSumStr)

        return result
    }

    private fun replaceTimeCell(xml: String, ref: String, timeText: String?): String {
        val parsed = TimeUtils.parse(timeText)
        return replaceCell(xml, ref) { styleAttr, _ ->
            if (parsed != null) {
                """<c r="$ref"$styleAttr><v>${TimeUtils.fractionOfDay(parsed)}</v></c>"""
            } else {
                """<c r="$ref"$styleAttr/>"""
            }
        }
    }

    private fun replaceFormulaValueCell(xml: String, ref: String, valueStr: String): String {
        return replaceCell(xml, ref) { styleAttr, innerContent ->
            val updatedInner = if (valueTagRegex.containsMatchIn(innerContent)) {
                valueTagRegex.replace(innerContent) { "<v>$valueStr</v>" }
            } else {
                "$innerContent<v>$valueStr</v>"
            }
            """<c r="$ref"$styleAttr>$updatedInner</c>"""
        }
    }

    private fun replaceCell(
        xml: String,
        ref: String,
        builder: (styleAttr: String, innerContent: String) -> String
    ): String {
        val regex = Regex(
            """<c r="${Regex.escape(ref)}"((?:\s+[a-zA-Z_:][a-zA-Z0-9_.:-]*="[^"]*")*)\s*(?:/>|>(.*?)</c>)""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        val match = regex.find(xml)
            ?: error("Célula $ref não encontrada no sheet1.xml da planilha modelo.")
        val attrs = match.groupValues[1]
        val innerContent = match.groupValues[2]
        val styleMatch = styleAttrRegex.find(attrs)
        val styleAttr = if (styleMatch != null) " ${styleMatch.value}" else ""
        val replacement = builder(styleAttr, innerContent)
        return xml.replaceRange(match.range, replacement)
    }

    private fun escapeXml(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
