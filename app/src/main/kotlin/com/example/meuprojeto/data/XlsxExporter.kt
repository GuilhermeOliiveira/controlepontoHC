package com.example.meuprojeto.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.YearMonth
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipInputStream

/**
 * Exportador de planilhas `.xlsx` sem dependências externas (como Apache POI).
 *
 * Preserva integralmente os estilos, imagens, larguras, mesclagens e fórmulas do modelo,
 * atualizando `xl/worksheets/sheet1.xml`, `xl/sharedStrings.xml`, `xl/workbook.xml`,
 * removendo metadados obsoletos do Google Sheets (`xl/metadata`) e gravando o container
 * ZIP estrito compatível com OPC (sem Data Descriptor / bit 3).
 */
object XlsxExporter {
    private val styleAttrRegex = Regex("""\bs="[^"]*"""")
    private val valueTagRegex = Regex("""<v>.*?</v>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val extLstRegex = Regex("""<extLst>.*?</extLst>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val calcPrSelfClosingRegex = Regex("""<calcPr\b([^>]*)/>""")
    private val metadataRelRegex = Regex("""<Relationship\b[^>]*\bTarget="metadata"[^>]*/?>""")
    private val metadataOverrideRegex = Regex("""<Override\b[^>]*\bPartName="/xl/metadata"[^>]*/?>""")
    private val sharedStringCellRegex = Regex("""<c\b[^>]*\bt="s"""")

    /**
     * Gera uma nova planilha `.xlsx` a partir de [template], preenchendo os dados de [month]
     * (incluindo feriados automáticos BR/SP respeitando [DayRecord.ignoreAutoHoliday] e períodos de [vacations])
     * em [output]. O chamador é responsável por fechar os streams fornecidos.
     */
    fun export(
        template: InputStream,
        output: OutputStream,
        month: MonthRecord,
        vacations: List<VacationPeriod> = emptyList(),
        employeeName: String? = null,
        employeeCpf: String? = null
    ) {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(template).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name != "xl/metadata") {
                    entries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStringsXml = entries["xl/sharedStrings.xml"]?.toString(Charsets.UTF_8)
            ?: """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="0" uniqueCount="0"></sst>"""
        val sharedStrings = SharedStringsTable.parse(sharedStringsXml)

        val origSheetXml = entries["xl/worksheets/sheet1.xml"]?.toString(Charsets.UTF_8)
            ?: error("xl/worksheets/sheet1.xml não encontrado no modelo.")
        val updatedSheetXml = updateSheetXml(
            xml = origSheetXml,
            month = month,
            vacations = vacations,
            sharedStrings = sharedStrings,
            employeeName = employeeName,
            employeeCpf = employeeCpf
        )
        entries["xl/worksheets/sheet1.xml"] = updatedSheetXml.toByteArray(Charsets.UTF_8)

        val totalSharedRefs = sharedStringCellRegex.findAll(updatedSheetXml).count()
        entries["xl/sharedStrings.xml"] = sharedStrings.toXml(totalSharedRefs).toByteArray(Charsets.UTF_8)

        entries["xl/workbook.xml"]?.let { wbBytes ->
            val updatedWb = updateWorkbookXml(wbBytes.toString(Charsets.UTF_8))
            entries["xl/workbook.xml"] = updatedWb.toByteArray(Charsets.UTF_8)
        }

        entries["xl/_rels/workbook.xml.rels"]?.let { relsBytes ->
            val updatedRels = metadataRelRegex.replace(relsBytes.toString(Charsets.UTF_8), "")
            entries["xl/_rels/workbook.xml.rels"] = updatedRels.toByteArray(Charsets.UTF_8)
        }

        entries["[Content_Types].xml"]?.let { ctBytes ->
            val updatedCt = metadataOverrideRegex.replace(ctBytes.toString(Charsets.UTF_8), "")
            entries["[Content_Types].xml"] = updatedCt.toByteArray(Charsets.UTF_8)
        }

        StrictZipWriter.write(entries, output)
    }

    internal fun updateWorkbookXml(xml: String): String {
        val withoutExtLst = extLstRegex.replace(xml, "")
        return when {
            withoutExtLst.contains("<calcPr/>") ->
                withoutExtLst.replace("<calcPr/>", """<calcPr fullCalcOnLoad="1"/>""")
            calcPrSelfClosingRegex.containsMatchIn(withoutExtLst) ->
                calcPrSelfClosingRegex.replace(withoutExtLst) { match ->
                    val attrs = match.groupValues[1]
                    if (attrs.contains("fullCalcOnLoad")) match.value else """<calcPr$attrs fullCalcOnLoad="1"/>"""
                }
            else -> withoutExtLst
        }
    }

    internal fun updateSheetXml(
        xml: String,
        month: MonthRecord,
        vacations: List<VacationPeriod> = emptyList(),
        sharedStrings: SharedStringsTable = SharedStringsTable.empty(),
        employeeName: String? = null,
        employeeCpf: String? = null
    ): String {
        val ym = YearMonth.of(month.year, month.month)
        val daysInMonth = ym.lengthOfMonth()
        val byDay = month.days.associateBy { it.day }
        val autoHolidays = BrazilSpHolidays.holidaysForMonth(ym)

        var result = xml
        val cleanName = employeeName?.trim().orEmpty()
        if (cleanName.isNotEmpty()) {
            result = replaceCell(result, "D4") { styleAttr, _ ->
                val idx = sharedStrings.indexOfOrAdd(cleanName)
                """<c r="D4"$styleAttr t="s"><v>$idx</v></c>"""
            }
        }

        if (employeeCpf != null) {
            val formattedCpf = CpfUtils.format(employeeCpf)
            result = replaceCell(result, "D5") { styleAttr, _ ->
                if (formattedCpf.isNotEmpty()) {
                    val idx = sharedStrings.indexOfOrAdd(formattedCpf)
                    """<c r="D5"$styleAttr t="s"><v>$idx</v></c>"""
                } else {
                    """<c r="D5"$styleAttr/>"""
                }
            }
        }

        result = replaceCell(result, "D6") { styleAttr, _ ->
            """<c r="D6"$styleAttr><v>${TimeUtils.excelSerial(ym)}</v></c>"""
        }

        var totalSecondsSum = 0L

        for (day in 1..31) {
            val row = day + 8
            val record = if (day <= daysInMonth) byDay[day] else null
            val date = if (day <= daysInMonth) ym.atDay(day) else null
            val isVacation = date != null &&
                (record?.type == DayType.FERIAS || vacations.any { it.contains(date) })

            if (isVacation) {
                result = replaceTimeCell(result, "B$row", null)
                result = replaceTimeCell(result, "C$row", null)
                result = replaceTimeCell(result, "D$row", null)
                result = replaceTimeCell(result, "E$row", null)
                result = replaceFormulaValueCell(result, "F$row", "0")
            } else {
                result = replaceTimeCell(result, "B$row", record?.entrada)
                result = replaceTimeCell(result, "C$row", record?.almocoInicio)
                result = replaceTimeCell(result, "D$row", record?.almocoFim)
                result = replaceTimeCell(result, "E$row", record?.saida)

                val dayDuration = record?.let { TimeUtils.totalDay(it) }
                val daySeconds = if (dayDuration != null && !dayDuration.isNegative) dayDuration.seconds else 0L
                totalSecondsSum += daySeconds
                val dayFractionStr = if (daySeconds > 0L) (daySeconds / 86400.0).toString() else "0"

                result = replaceFormulaValueCell(result, "F$row", dayFractionStr)
            }

            val obs = if (date != null) {
                if (isVacation) {
                    "Férias"
                } else {
                    val activeAutoHoliday = TimeUtils.effectiveAutoHoliday(record, autoHolidays[day])
                    val manualObs = record?.observacao?.trim().orEmpty()
                    when {
                        manualObs.isNotEmpty() -> manualObs
                        record != null && record.type != DayType.NORMAL -> when (record.type) {
                            DayType.ATESTADO -> "Atestado"
                            DayType.FERIADO -> activeAutoHoliday?.name ?: "Feriado"
                            DayType.FOLGA -> "Folga"
                            DayType.FERIAS -> "Férias"
                            DayType.NORMAL -> ""
                        }
                        activeAutoHoliday != null -> activeAutoHoliday.name
                        else -> ""
                    }
                }
            } else {
                ""
            }

            result = replaceCell(result, "G$row") { styleAttr, _ ->
                if (obs.isNotEmpty()) {
                    val idx = sharedStrings.indexOfOrAdd(obs)
                    """<c r="G$row"$styleAttr t="s"><v>$idx</v></c>"""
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

    private fun sanitizeXmlText(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val code = ch.code
            if (code == 0x9 || code == 0xA || code == 0xD || code >= 0x20) {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun escapeXml(text: String): String {
        val clean = sanitizeXmlText(text)
        val sb = StringBuilder(clean.length)
        for (ch in clean) {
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

    private fun unescapeXml(text: String): String {
        return text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }

    /**
     * Gerencia `xl/sharedStrings.xml` preservando exatamente as entradas originais (`0..15`)
     * e reutilizando/adicionando strings da coluna de observações.
     */
    internal class SharedStringsTable private constructor(
        private val rawItems: MutableList<String>,
        private val textToIndex: MutableMap<String, Int>
    ) {
        fun indexOfOrAdd(rawText: String): Int {
            val clean = sanitizeXmlText(rawText)
            textToIndex[clean]?.let { return it }
            val index = rawItems.size
            val spaceAttr = if (clean.startsWith(' ') || clean.endsWith(' ')) {
                """ xml:space="preserve""""
            } else {
                ""
            }
            rawItems += "<si><t$spaceAttr>${escapeXml(clean)}</t></si>"
            textToIndex[clean] = index
            return index
        }

        fun toXml(totalRefCount: Int): String {
            return buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append('\r')
                append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="$totalRefCount" uniqueCount="${rawItems.size}">""")
                for (item in rawItems) {
                    append(item)
                }
                append("</sst>")
            }
        }

        companion object {
            private val siRegex = Regex("""<si\b[^>]*>.*?</si>""", setOf(RegexOption.DOT_MATCHES_ALL))
            private val tRegex = Regex("""<t\b[^>]*>(.*?)</t>""", setOf(RegexOption.DOT_MATCHES_ALL))

            fun empty(): SharedStringsTable = SharedStringsTable(mutableListOf(), mutableMapOf())

            fun parse(xml: String): SharedStringsTable {
                val items = mutableListOf<String>()
                val map = mutableMapOf<String, Int>()
                for (match in siRegex.findAll(xml)) {
                    val siXml = match.value
                    val idx = items.size
                    items += siXml
                    val combinedText = tRegex.findAll(siXml).joinToString("") { tMatch ->
                        unescapeXml(tMatch.groupValues[1])
                    }
                    map.putIfAbsent(combinedText, idx)
                }
                return SharedStringsTable(items, map)
            }
        }
    }

    /**
     * Escritor ZIP OPC-compliant que grava CRC-32, tamanho comprimido e tamanho real diretamente
     * no Local File Header (`flags = 0` ou `0x0800` para UTF-8, sem bit 3 / Data Descriptor),
     * evitando que Excel e visualizadores móveis apontem a planilha como corrompida.
     */
    private object StrictZipWriter {
        private const val LOCAL_FILE_HEADER_SIG = 0x04034b50
        private const val CENTRAL_DIR_HEADER_SIG = 0x02014b50
        private const val END_OF_CENTRAL_DIR_SIG = 0x06054b50
        private const val VERSION_NEEDED = 20
        private const val METHOD_DEFLATED = 8
        private const val FIXED_DOS_TIME = 0
        private const val FIXED_DOS_DATE = 0x5421 // 2022-01-01 valid DOS date
        private const val FLAG_UTF8 = 0x0800

        private data class WrittenEntry(
            val nameBytes: ByteArray,
            val flags: Int,
            val crc32: Long,
            val compressedSize: Long,
            val uncompressedSize: Long,
            val localHeaderOffset: Long
        )

        fun write(entries: Map<String, ByteArray>, output: OutputStream) {
            val written = ArrayList<WrittenEntry>(entries.size)
            var offset = 0L

            for ((name, rawBytes) in entries) {
                val nameBytes = name.toByteArray(Charsets.UTF_8)
                val flags = if (name.all { it.code < 128 }) 0 else FLAG_UTF8
                val crc = CRC32().apply { update(rawBytes) }.value
                val compressed = compressDeflate(rawBytes)

                val lfh = ByteBuffer.allocate(30 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putInt(LOCAL_FILE_HEADER_SIG)
                    putShort(VERSION_NEEDED.toShort())
                    putShort(flags.toShort())
                    putShort(METHOD_DEFLATED.toShort())
                    putShort(FIXED_DOS_TIME.toShort())
                    putShort(FIXED_DOS_DATE.toShort())
                    putInt(crc.toInt())
                    putInt(compressed.size)
                    putInt(rawBytes.size)
                    putShort(nameBytes.size.toShort())
                    putShort(0.toShort())
                    put(nameBytes)
                }.array()

                output.write(lfh)
                output.write(compressed)

                written += WrittenEntry(
                    nameBytes = nameBytes,
                    flags = flags,
                    crc32 = crc,
                    compressedSize = compressed.size.toLong(),
                    uncompressedSize = rawBytes.size.toLong(),
                    localHeaderOffset = offset
                )
                offset += lfh.size + compressed.size
            }

            val centralDirOffset = offset
            var centralDirSize = 0L

            for (item in written) {
                val cdh = ByteBuffer.allocate(46 + item.nameBytes.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putInt(CENTRAL_DIR_HEADER_SIG)
                    putShort(VERSION_NEEDED.toShort())
                    putShort(VERSION_NEEDED.toShort())
                    putShort(item.flags.toShort())
                    putShort(METHOD_DEFLATED.toShort())
                    putShort(FIXED_DOS_TIME.toShort())
                    putShort(FIXED_DOS_DATE.toShort())
                    putInt(item.crc32.toInt())
                    putInt(item.compressedSize.toInt())
                    putInt(item.uncompressedSize.toInt())
                    putShort(item.nameBytes.size.toShort())
                    putShort(0.toShort())
                    putShort(0.toShort())
                    putShort(0.toShort())
                    putShort(0.toShort())
                    putInt(0)
                    putInt(item.localHeaderOffset.toInt())
                    put(item.nameBytes)
                }.array()
                output.write(cdh)
                centralDirSize += cdh.size
            }

            val eocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(END_OF_CENTRAL_DIR_SIG)
                putShort(0.toShort())
                putShort(0.toShort())
                putShort(written.size.toShort())
                putShort(written.size.toShort())
                putInt(centralDirSize.toInt())
                putInt(centralDirOffset.toInt())
                putShort(0.toShort())
            }.array()

            output.write(eocd)
            output.flush()
        }

        private fun compressDeflate(raw: ByteArray): ByteArray {
            val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
            return try {
                deflater.setInput(raw)
                deflater.finish()
                val baos = ByteArrayOutputStream(maxOf(64, raw.size / 2))
                val buffer = ByteArray(4096)
                while (!deflater.finished()) {
                    val count = deflater.deflate(buffer)
                    if (count > 0) {
                        baos.write(buffer, 0, count)
                    } else if (deflater.needsInput()) {
                        break
                    }
                }
                baos.toByteArray()
            } finally {
                deflater.end()
            }
        }
    }
}
