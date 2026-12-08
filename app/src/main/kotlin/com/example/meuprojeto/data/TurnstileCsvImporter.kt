package com.example.meuprojeto.data

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Dia consolidado extraído de um relatório de catraca:
 * primeira entrada e última saída registradas naquela data.
 */
data class TurnstileImportedDay(
    val date: LocalDate,
    val firstEntry: String?,
    val lastExit: String?,
    val eventCount: Int
)

/**
 * Resultado completo da leitura de uma planilha/CSV de catraca antes da confirmação do usuário.
 */
data class TurnstileImportPreview(
    val fileName: String,
    val days: List<TurnstileImportedDay>,
    val totalEventsRead: Int,
    val filteredByCpf: Boolean
) {
    val startDate: LocalDate? get() = days.firstOrNull()?.date
    val endDate: LocalDate? get() = days.lastOrNull()?.date
    val affectedMonths: List<YearMonth>
        get() = days.map { YearMonth.from(it.date) }.distinct().sorted()
}

/**
 * Importador de relatórios CSV de catraca (como "Painel Relatório de Catracas").
 *
 * Suporta automaticamente UTF-16LE/BE (com ou sem BOM), UTF-8 (com ou sem BOM) e Windows-1252,
 * delimitadores `;` ou `,`, horários com hora de 1 ou 2 dígitos (`7:14:01` ou `07:14:01`),
 * valores de CPF no formato Excel (`="00000000000"`) e múltiplas entradas/saídas no mesmo dia,
 * consolidando sempre a primeira entrada e a última saída de cada data.
 */
object TurnstileCsvImporter {
    private val dateTimeFormatters = listOf(
        DateTimeFormatter.ofPattern("d/M/yyyy H:mm:ss"),
        DateTimeFormatter.ofPattern("d/M/yyyy H:mm"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd H:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd H:mm"),
        DateTimeFormatter.ofPattern("d-M-yyyy H:mm:ss"),
        DateTimeFormatter.ofPattern("d-M-yyyy H:mm")
    )

    private val dateTimeHeaders = setOf(
        "DATA_HORA", "DATA/HORA", "DATAHORA", "DATA E HORA", "DATA HORA", "TIMESTAMP"
    )
    private val directionHeaders = setOf(
        "DIRECAO", "SENTIDO", "EVENTO", "TIPO", "MOVIMENTO"
    )
    private val cpfHeaders = setOf("CPF", "NR_CPF", "NUM_CPF")

    private enum class EventDirection { ENTRY, EXIT, UNKNOWN }

    private data class RawEvent(
        val dateTime: LocalDateTime,
        val direction: EventDirection,
        val cpfDigits: String
    )

    /**
     * Decodifica os bytes brutos detectando UTF-16LE/BE (com ou sem BOM), UTF-8 e Windows-1252.
     */
    internal fun decodeText(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""

        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }

        // Heurística para UTF-16 sem BOM (comum em exportações de catraca/BI no Windows)
        val sampleLen = minOf(bytes.size, 256)
        var oddZeros = 0
        var evenZeros = 0
        for (i in 0 until sampleLen) {
            if (bytes[i] == 0.toByte()) {
                if (i % 2 == 1) oddZeros++ else evenZeros++
            }
        }
        if (oddZeros > sampleLen / 4 && evenZeros < sampleLen / 10) {
            return String(bytes, Charsets.UTF_16LE)
        }
        if (evenZeros > sampleLen / 4 && oddZeros < sampleLen / 10) {
            return String(bytes, Charsets.UTF_16BE)
        }

        val utf8 = runCatching {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrNull()

        return utf8 ?: String(bytes, runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1))
    }

    /**
     * Faz o parse dos bytes do arquivo de catraca e agrupa primeira entrada e última saída por dia.
     * Se houver mais de um CPF no arquivo e [preferredCpf] corresponder a registros presentes,
     * filtra automaticamente apenas os registros desse colaborador.
     */
    fun parse(
        bytes: ByteArray,
        fileName: String = "catraca.csv",
        preferredCpf: String = ""
    ): TurnstileImportPreview {
        val text = decodeText(bytes).trimStart('\uFEFF')
        val lines = text.lineSequence()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }
            .toList()

        require(lines.size >= 2) {
            "O arquivo selecionado não contém registros de catraca válidos."
        }

        val headerLine = lines.first()
        val delimiter = if (headerLine.count { it == ';' } >= headerLine.count { it == ',' }) ';' else ','
        val headers = splitCsvLine(headerLine, delimiter).map { normalizeToken(it) }

        val dateTimeIdx = headers.indexOfFirst { it in dateTimeHeaders }
        require(dateTimeIdx >= 0) {
            "Coluna DATA_HORA não encontrada no cabeçalho do arquivo CSV."
        }
        val directionIdx = headers.indexOfFirst { it in directionHeaders }
        val cpfIdx = headers.indexOfFirst { it in cpfHeaders }

        val parsedEvents = mutableListOf<RawEvent>()
        for (lineIndex in 1 until lines.size) {
            val cols = splitCsvLine(lines[lineIndex], delimiter)
            if (dateTimeIdx >= cols.size) continue

            val dt = parseDateTime(cols[dateTimeIdx]) ?: continue
            val dir = if (directionIdx in cols.indices) {
                parseDirection(cols[directionIdx])
            } else {
                EventDirection.UNKNOWN
            }
            val cpfDigits = if (cpfIdx in cols.indices) {
                CpfUtils.digitsOnly(cols[cpfIdx])
            } else {
                ""
            }
            parsedEvents += RawEvent(dateTime = dt, direction = dir, cpfDigits = cpfDigits)
        }

        require(parsedEvents.isNotEmpty()) {
            "Nenhum registro com data e hora válidos foi encontrado no arquivo."
        }

        val cleanPreferredCpf = CpfUtils.digitsOnly(preferredCpf)
        val distinctCpfs = parsedEvents.map { it.cpfDigits }.filter { it.length == 11 }.toSet()
        val shouldFilterByCpf = distinctCpfs.size > 1 &&
            cleanPreferredCpf.length == 11 &&
            cleanPreferredCpf in distinctCpfs

        val relevantEvents = if (shouldFilterByCpf) {
            parsedEvents.filter { it.cpfDigits == cleanPreferredCpf }
        } else {
            parsedEvents
        }

        val days = relevantEvents
            .groupBy { it.dateTime.toLocalDate() }
            .toSortedMap()
            .map { (date, dayEvents) ->
                val sorted = dayEvents.sortedBy { it.dateTime }
                val entries = sorted.filter { it.direction == EventDirection.ENTRY }
                val exits = sorted.filter { it.direction == EventDirection.EXIT }

                val firstEntryTime: LocalTime? = when {
                    entries.isNotEmpty() -> entries.first().dateTime.toLocalTime()
                    directionIdx < 0 -> sorted.first().dateTime.toLocalTime()
                    else -> null
                }
                val lastExitTime: LocalTime? = when {
                    exits.isNotEmpty() -> exits.last().dateTime.toLocalTime()
                    directionIdx < 0 && sorted.size >= 2 -> sorted.last().dateTime.toLocalTime()
                    else -> null
                }

                val validExitTime = if (firstEntryTime != null && lastExitTime != null && lastExitTime.isBefore(firstEntryTime)) {
                    exits.lastOrNull { !it.dateTime.toLocalTime().isBefore(firstEntryTime) }?.dateTime?.toLocalTime()
                } else {
                    lastExitTime
                }

                TurnstileImportedDay(
                    date = date,
                    firstEntry = firstEntryTime?.let { TimeUtils.format(it) },
                    lastExit = validExitTime?.let { TimeUtils.format(it) },
                    eventCount = sorted.size
                )
            }

        return TurnstileImportPreview(
            fileName = fileName,
            days = days,
            totalEventsRead = relevantEvents.size,
            filteredByCpf = shouldFilterByCpf
        )
    }

    private fun parseDateTime(raw: String): LocalDateTime? {
        val cleaned = raw.trim().trim('"')
        if (cleaned.isEmpty()) return null
        for (fmt in dateTimeFormatters) {
            val parsed = runCatching { LocalDateTime.parse(cleaned, fmt) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseDirection(raw: String): EventDirection {
        val norm = normalizeToken(raw)
        return when {
            norm.contains("ENTRADA") || norm == "E" || norm == "IN" -> EventDirection.ENTRY
            norm.contains("SAIDA") || norm == "S" || norm == "OUT" -> EventDirection.EXIT
            else -> EventDirection.UNKNOWN
        }
    }

    private fun normalizeToken(raw: String): String {
        val stripped = raw.trim().trim('"').trimStart('\uFEFF')
        val decomposed = Normalizer.normalize(stripped, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .uppercase()
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result += current.toString().trim()
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result += current.toString().trim()
        return result
    }
}
