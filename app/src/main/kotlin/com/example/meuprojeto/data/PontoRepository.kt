package com.example.meuprojeto.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.time.YearMonth

/**
 * Repositório local responsável pela persistência dos registros mensais e horários padrão em JSON.
 * Os arquivos são armazenados no armazenamento interno do app (`filesDir/ponto/`).
 */
class PontoRepository(context: Context) {
    private val dir = File(context.filesDir, "ponto").apply { mkdirs() }
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private fun monthFile(ym: YearMonth): File =
        File(dir, "%04d-%02d.json".format(ym.year, ym.monthValue))

    private fun defaultsFile(): File = File(dir, "defaults.json")

    suspend fun load(ym: YearMonth): MonthRecord = withContext(Dispatchers.IO) {
        val file = monthFile(ym)
        if (!file.exists()) {
            return@withContext MonthRecord(year = ym.year, month = ym.monthValue)
        }
        runCatching {
            json.decodeFromString<MonthRecord>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            MonthRecord(year = ym.year, month = ym.monthValue)
        }
    }

    suspend fun save(month: MonthRecord) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val ym = YearMonth.of(month.year, month.month)
        val sorted = month.copy(days = month.days.sortedBy { it.day })
        monthFile(ym).writeText(json.encodeToString(sorted), Charsets.UTF_8)
    }

    suspend fun loadDefaults(): DefaultTimes = withContext(Dispatchers.IO) {
        val file = defaultsFile()
        if (!file.exists()) return@withContext DefaultTimes()
        runCatching {
            json.decodeFromString<DefaultTimes>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            DefaultTimes()
        }
    }

    suspend fun saveDefaults(defaults: DefaultTimes) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        defaultsFile().writeText(json.encodeToString(defaults), Charsets.UTF_8)
    }
}
