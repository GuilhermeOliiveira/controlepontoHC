package com.example.meuprojeto.data

import android.content.Context
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.time.YearMonth

enum class CloudSyncStatus {
    SUCCESS,
    TABLES_NOT_CREATED,
    FAILED
}

/**
 * Repositório local + sincronização opcional com Supabase Postgrest.
 * Mantém persistência offline-first por usuário em `filesDir/ponto/<userId>/`.
 */
class PontoRepository(
    context: Context,
    private val supabase: SupabaseClient = SupabaseClientProvider.client
) {
    private val rootDir = File(context.filesDir, "ponto").apply { mkdirs() }
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Volatile
    private var cloudTablesUnavailable: Boolean = false

    private fun userDir(userId: String): File {
        val safeId = userId.ifBlank { "local" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(rootDir, safeId).apply { mkdirs() }
    }

    private fun monthFile(userId: String, ym: YearMonth): File =
        File(userDir(userId), "%04d-%02d.json".format(ym.year, ym.monthValue))

    private fun defaultsFile(userId: String): File = File(userDir(userId), "defaults.json")

    private fun vacationsFile(userId: String): File = File(userDir(userId), "vacations.json")

    suspend fun load(userId: String, ym: YearMonth): MonthRecord = withContext(Dispatchers.IO) {
        val file = monthFile(userId, ym)
        if (!file.exists()) {
            return@withContext MonthRecord(year = ym.year, month = ym.monthValue)
        }
        runCatching {
            json.decodeFromString<MonthRecord>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            MonthRecord(year = ym.year, month = ym.monthValue)
        }
    }

    suspend fun loadYear(userId: String, year: Int): Map<Int, MonthRecord> = withContext(Dispatchers.IO) {
        (1..12).associateWith { month ->
            load(userId, YearMonth.of(year, month))
        }
    }

    suspend fun save(userId: String, month: MonthRecord) = withContext(Dispatchers.IO) {
        val ym = YearMonth.of(month.year, month.month)
        val sorted = month.copy(days = month.days.sortedBy { it.day })
        monthFile(userId, ym).writeText(json.encodeToString(sorted), Charsets.UTF_8)
        syncMonthToCloud(userId, sorted)
    }

    suspend fun loadDefaults(userId: String): DefaultTimes = withContext(Dispatchers.IO) {
        val file = defaultsFile(userId)
        if (!file.exists()) return@withContext DefaultTimes()
        runCatching {
            json.decodeFromString<DefaultTimes>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            DefaultTimes()
        }
    }

    suspend fun saveDefaults(userId: String, defaults: DefaultTimes) = withContext(Dispatchers.IO) {
        defaultsFile(userId).writeText(json.encodeToString(defaults), Charsets.UTF_8)
    }

    suspend fun loadVacations(userId: String): VacationConfig = withContext(Dispatchers.IO) {
        val file = vacationsFile(userId)
        if (!file.exists()) return@withContext VacationConfig()
        runCatching {
            json.decodeFromString<VacationConfig>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            VacationConfig()
        }
    }

    suspend fun saveVacations(userId: String, config: VacationConfig) = withContext(Dispatchers.IO) {
        vacationsFile(userId).writeText(json.encodeToString(config), Charsets.UTF_8)
        syncVacationsToCloud(userId, config)
    }

    /**
     * Sincroniza os registros do ano e férias do Supabase para o dispositivo local.
     */
    suspend fun pullFromCloud(
        userId: String,
        year: Int,
        forceRetry: Boolean = false
    ): CloudSyncStatus = withContext(Dispatchers.IO) {
        if (userId.isBlank()) return@withContext CloudSyncStatus.FAILED
        if (forceRetry) cloudTablesUnavailable = false
        if (cloudTablesUnavailable) return@withContext CloudSyncStatus.TABLES_NOT_CREATED

        var missingTables = false

        val recordsResult = runCatching {
            val remoteRows = supabase.from("time_records")
                .select {
                    filter {
                        eq("user_id", userId)
                        eq("year", year)
                    }
                }
                .decodeList<TimeRecordRow>()

            if (remoteRows.isNotEmpty()) {
                val grouped = remoteRows.groupBy { it.month }
                for ((monthNum, rows) in grouped) {
                    val ym = YearMonth.of(year, monthNum)
                    val local = load(userId, ym)
                    val mergedByDay = local.days.associateBy { it.day }.toMutableMap()
                    for (r in rows) {
                        val parsedType = runCatching { DayType.valueOf(r.dayType) }.getOrDefault(DayType.NORMAL)
                        mergedByDay[r.day] = DayRecord(
                            day = r.day,
                            entrada = r.entrada,
                            almocoInicio = r.almocoInicio,
                            almocoFim = r.almocoFim,
                            saida = r.saida,
                            observacao = r.observacao,
                            type = parsedType
                        )
                    }
                    val merged = MonthRecord(year, monthNum, mergedByDay.values.sortedBy { it.day })
                    monthFile(userId, ym).writeText(json.encodeToString(merged), Charsets.UTF_8)
                }
            }
        }.onFailure { err ->
            if (isMissingTableError(err)) missingTables = true
        }

        val vacationsResult = if (!missingTables) {
            runCatching {
                val remoteVacations = supabase.from("vacations")
                    .select {
                        filter { eq("user_id", userId) }
                    }
                    .decodeList<VacationRow>()

                if (remoteVacations.isNotEmpty()) {
                    val localCfg = loadVacations(userId)
                    val periods = remoteVacations.map { r ->
                        VacationPeriod(
                            id = r.id,
                            startDate = r.startDate,
                            endDate = r.endDate,
                            sellDays = r.sellDays,
                            status = runCatching { VacationStatus.valueOf(r.status) }
                                .getOrDefault(VacationStatus.PLANEJADA),
                            notes = r.notes
                        )
                    }.sortedBy { it.startDate }
                    vacationsFile(userId).writeText(
                        json.encodeToString(localCfg.copy(periods = periods)),
                        Charsets.UTF_8
                    )
                }
            }.onFailure { err ->
                if (isMissingTableError(err)) missingTables = true
            }
        } else {
            Result.failure(IllegalStateException("404"))
        }

        if (missingTables) {
            cloudTablesUnavailable = true
            return@withContext CloudSyncStatus.TABLES_NOT_CREATED
        }

        if (recordsResult.isSuccess || vacationsResult.isSuccess) {
            CloudSyncStatus.SUCCESS
        } else {
            CloudSyncStatus.FAILED
        }
    }

    private suspend fun syncMonthToCloud(userId: String, month: MonthRecord) {
        if (userId.isBlank() || cloudTablesUnavailable) return
        runCatching {
            val rows = month.days.map { d ->
                TimeRecordRow(
                    id = "${userId}_${month.year}_${month.month}_${d.day}",
                    userId = userId,
                    year = month.year,
                    month = month.month,
                    day = d.day,
                    entrada = d.entrada,
                    almocoInicio = d.almocoInicio,
                    almocoFim = d.almocoFim,
                    saida = d.saida,
                    dayType = d.type.name,
                    observacao = d.observacao
                )
            }
            if (rows.isNotEmpty()) {
                supabase.from("time_records").upsert(rows)
            }
        }.onFailure { err ->
            if (isMissingTableError(err)) cloudTablesUnavailable = true
        }
    }

    private suspend fun syncVacationsToCloud(userId: String, config: VacationConfig) {
        if (userId.isBlank() || cloudTablesUnavailable) return
        runCatching {
            supabase.from("vacations").delete {
                filter { eq("user_id", userId) }
            }
            val rows = config.periods.map { p ->
                VacationRow(
                    id = p.id,
                    userId = userId,
                    startDate = p.startDate,
                    endDate = p.endDate,
                    sellDays = p.sellDays,
                    status = p.status.name,
                    notes = p.notes
                )
            }
            if (rows.isNotEmpty()) {
                supabase.from("vacations").upsert(rows)
            }
        }.onFailure { err ->
            if (isMissingTableError(err)) cloudTablesUnavailable = true
        }
    }

    private fun isMissingTableError(err: Throwable): Boolean {
        val msg = err.message.orEmpty()
        return msg.contains("404") || msg.contains("PGRST205") || msg.contains("Could not find the table", ignoreCase = true)
    }
}
