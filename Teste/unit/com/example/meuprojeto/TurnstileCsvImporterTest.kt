package com.example.meuprojeto

import com.example.meuprojeto.data.TurnstileCsvImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import java.time.LocalDate
import java.time.YearMonth

class TurnstileCsvImporterTest {
    @Test
    fun parsesUtf16LeWithoutBomWithMultipleEntriesAndExitsPerDay() {
        val csv = buildString {
            appendLine("NOME;RELOGIO_CATRACA;CODIGO_DO_CRACHA;DIRECAO;ID_COLAB;CPF;DATA_HORA;BLOQUEIO;AREA;TERMINAL;CD_EMPRESA")
            // Múltiplas entradas e saídas no mesmo dia (fora de ordem propositalmente) + hora com 1 dígito
            appendLine("""COLABORADOR TESTE;CATRACA;1001;SAIDA;10;="11122233344";01/10/2026 9:15:10;CATRACA 1;AREA 1;;""")
            appendLine("""COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";01/10/2026 7:14:01;CATRACA 1;AREA 1;;""")
            appendLine("""COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";01/10/2026 9:22:00;CATRACA 1;AREA 1;;""")
            appendLine("""COLABORADOR TESTE;CATRACA;1001;SAIDA;10;="11122233344";01/10/2026 16:48:59;CATRACA 1;AREA 1;;""")
            // Segundo mês (novembro) com saída e entrada dupla
            appendLine("""COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";05/11/2026 08:02:11;CATRACA 1;AREA 1;;""")
            appendLine("""COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";05/11/2026 08:02:15;CATRACA 1;AREA 1;;""")
            appendLine("""COLABORADOR TESTE;CATRACA;1001;SAIDA;10;="11122233344";05/11/2026 17:10:00;CATRACA 1;AREA 1;;""")
            // Dia com apenas entrada (sem saída ainda)
            appendLine("""COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";08/12/2026 7:55:00;CATRACA 1;AREA 1;;""")
            // Dia com apenas saída
            appendLine("""COLABORADOR TESTE;CATRACA;1001;SAIDA;10;="11122233344";09/12/2026 18:05:00;CATRACA 1;AREA 1;;""")
        }

        val utf16LeNoBom = csv.toByteArray(Charsets.UTF_16LE)
        val preview = TurnstileCsvImporter.parse(utf16LeNoBom, "relatorio.csv")

        assertFalse(preview.filteredByCpf)
        assertEquals(9, preview.totalEventsRead)
        assertEquals(4, preview.days.size)
        assertEquals(
            listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11), YearMonth.of(2026, 12)),
            preview.affectedMonths
        )

        val day1 = preview.days[0]
        assertEquals(LocalDate.of(2026, 10, 1), day1.date)
        assertEquals("07:14", day1.firstEntry)
        assertEquals("16:48", day1.lastExit)
        assertEquals(4, day1.eventCount)

        val day2 = preview.days[1]
        assertEquals(LocalDate.of(2026, 11, 5), day2.date)
        assertEquals("08:02", day2.firstEntry)
        assertEquals("17:10", day2.lastExit)

        val onlyEntry = preview.days[2]
        assertEquals("07:55", onlyEntry.firstEntry)
        assertNull(onlyEntry.lastExit)

        val onlyExit = preview.days[3]
        assertNull(onlyExit.firstEntry)
        assertEquals("18:05", onlyExit.lastExit)
    }

    @Test
    fun supportsBomUtf8Windows1252AndFiltersMultipleCpfsWhenUserCpfMatches() {
        val multiUserCsv = """
            NOME;DIRECAO;CPF;DATA_HORA
            OUTRA PESSOA;ENTRADA;="99988877766";02/10/2026 09:00:00
            OUTRA PESSOA;SAIDA;="99988877766";02/10/2026 18:00:00
            JOÃO TESTE;ENTRADA;="11122233344";02/10/2026 07:30:00
            JOÃO TESTE;SAIDA;="11122233344";02/10/2026 16:30:00
        """.trimIndent()

        // Testa com Windows-1252 (contém 'Ã' em JOÃO)
        val win1252Bytes = multiUserCsv.toByteArray(Charset.forName("windows-1252"))
        val previewWin = TurnstileCsvImporter.parse(
            bytes = win1252Bytes,
            fileName = "multi.csv",
            preferredCpf = "111.222.333-44"
        )
        assertTrue(previewWin.filteredByCpf)
        assertEquals(2, previewWin.totalEventsRead)
        assertEquals(1, previewWin.days.size)
        assertEquals("07:30", previewWin.days[0].firstEntry)
        assertEquals("16:30", previewWin.days[0].lastExit)

        // Testa com UTF-16LE + BOM e UTF-8 + BOM
        val bomUtf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + multiUserCsv.toByteArray(Charsets.UTF_16LE)
        val preview16 = TurnstileCsvImporter.parse(bomUtf16Le, preferredCpf = "11122233344")
        assertEquals("07:30", preview16.days[0].firstEntry)

        val bomUtf8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + multiUserCsv.toByteArray(Charsets.UTF_8)
        val previewUtf8 = TurnstileCsvImporter.parse(bomUtf8, preferredCpf = "11122233344")
        assertEquals("16:30", previewUtf8.days[0].lastExit)
    }
}
