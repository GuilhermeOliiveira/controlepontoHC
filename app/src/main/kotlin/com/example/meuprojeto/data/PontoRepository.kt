package com.example.meuprojeto.data

import android.content.Context
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.YearMonth

@Serializable
private data class RemoteDayOnly(val day: Int)

@Serializable
private data class RemoteIdOnly(val id: String)

enum class CloudSyncStatus {
    SUCCESS,
    TABLES_NOT_CREATED,
    FAILED
}

/**
 * Repositório offline-first com sincronização em tempo real com Supabase Postgrest.
 * Mantém persistência local por usuário em `filesDir/ponto/<userId>/` e uma fila
 * de alterações pendentes (`pending_sync.json`) quando o dispositivo estiver sem internet.
 */
class PontoRepository(
    context: Context,
    private val supabase: SupabaseClient = SupabaseClientProvider.client
) {
    private val rootDir = File(context.filesDir, "ponto").apply { mkdirs() }
    private val syncMutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Volatile
    private var cloudTablesUnavailable: Boolean = false

    @Volatile
    var lastSyncError: String? = null
        private set

    private fun userDir(userId: String): File {
        val safeId = userId.ifBlank { "local" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(rootDir, safeId).apply { mkdirs() }
    }

    private fun monthFile(userId: String, ym: YearMonth): File =
        File(userDir(userId), "%04d-%02d.json".format(ym.year, ym.monthValue))

    private fun defaultsFile(userId: String): File = File(userDir(userId), "defaults.json")

    private fun vacationsFile(userId: String): File = File(userDir(userId), "vacations.json")

    private fun pendingFile(userId: String): File = File(userDir(userId), "pending_sync.json")

    private fun monthKey(ym: YearMonth): String = "%04d-%02d".format(ym.year, ym.monthValue)

    suspend fun load(userId: String, ym: YearMonth): MonthRecord = withContext(Dispatchers.IO) {
        readMonthLocal(userId, ym)
    }

    private fun readMonthLocal(userId: String, ym: YearMonth): MonthRecord {
        val file = monthFile(userId, ym)
        if (!file.exists()) {
            return MonthRecord(year = ym.year, month = ym.monthValue)
        }
        return runCatching {
            json.decodeFromString<MonthRecord>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            MonthRecord(year = ym.year, month = ym.monthValue)
        }
    }

    suspend fun loadYear(userId: String, year: Int): Map<Int, MonthRecord> = withContext(Dispatchers.IO) {
        (1..12).associateWith { month ->
            readMonthLocal(userId, YearMonth.of(year, month))
        }
    }

    suspend fun loadDefaults(userId: String): DefaultTimes = withContext(Dispatchers.IO) {
        readDefaultsLocal(userId)
    }

    private fun readDefaultsLocal(userId: String): DefaultTimes {
        val file = defaultsFile(userId)
        if (!file.exists()) return DefaultTimes()
        return runCatching {
            json.decodeFromString<DefaultTimes>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            DefaultTimes()
        }
    }

    suspend fun loadVacations(userId: String): VacationConfig = withContext(Dispatchers.IO) {
        readVacationsLocal(userId)
    }

    private fun readVacationsLocal(userId: String): VacationConfig {
        val file = vacationsFile(userId)
        if (!file.exists()) return VacationConfig()
        return runCatching {
            json.decodeFromString<VacationConfig>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            VacationConfig()
        }
    }

    suspend fun loadPendingQueue(userId: String): PendingSyncQueue = withContext(Dispatchers.IO) {
        if (userId.isBlank()) return@withContext PendingSyncQueue()
        readPendingQueueLocal(userId)
    }

    private fun readPendingQueueLocal(userId: String): PendingSyncQueue {
        val file = pendingFile(userId)
        if (!file.exists()) return PendingSyncQueue()
        return runCatching {
            json.decodeFromString<PendingSyncQueue>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            PendingSyncQueue()
        }
    }

    private fun writePendingQueueLocal(userId: String, queue: PendingSyncQueue) {
        if (userId.isBlank()) return
        val file = pendingFile(userId)
        if (!queue.hasPending) {
            if (file.exists()) file.delete()
        } else {
            file.writeText(json.encodeToString(queue), Charsets.UTF_8)
        }
    }

    private suspend fun updatePendingQueue(
        userId: String,
        transform: (PendingSyncQueue) -> PendingSyncQueue
    ): PendingSyncQueue = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val updated = transform(readPendingQueueLocal(userId))
            writePendingQueueLocal(userId, updated)
            updated
        }
    }

    suspend fun saveMonthLocal(userId: String, month: MonthRecord): PendingSyncQueue =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                val ym = YearMonth.of(month.year, month.month)
                val sorted = month.copy(days = month.days.sortedBy { it.day })
                monthFile(userId, ym).writeText(json.encodeToString(sorted), Charsets.UTF_8)
                if (userId.isBlank()) return@withLock PendingSyncQueue()
                val queue = readPendingQueueLocal(userId)
                val updated = queue.copy(pendingMonths = queue.pendingMonths + monthKey(ym))
                writePendingQueueLocal(userId, updated)
                updated
            }
        }

    suspend fun saveDefaultsLocal(userId: String, defaults: DefaultTimes): PendingSyncQueue =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                defaultsFile(userId).writeText(json.encodeToString(defaults), Charsets.UTF_8)
                if (userId.isBlank()) return@withLock PendingSyncQueue()
                val queue = readPendingQueueLocal(userId).copy(pendingDefaults = true)
                writePendingQueueLocal(userId, queue)
                queue
            }
        }

    suspend fun saveVacationsLocal(userId: String, config: VacationConfig): PendingSyncQueue =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                vacationsFile(userId).writeText(json.encodeToString(config), Charsets.UTF_8)
                if (userId.isBlank()) return@withLock PendingSyncQueue()
                val queue = readPendingQueueLocal(userId).copy(pendingVacations = true)
                writePendingQueueLocal(userId, queue)
                queue
            }
        }

    suspend fun pushMonthToCloud(userId: String, ym: YearMonth): CloudSyncStatus =
        withContext(Dispatchers.IO) {
            if (userId.isBlank()) return@withContext CloudSyncStatus.FAILED
            syncMutex.withLock {
                if (cloudTablesUnavailable) return@withLock CloudSyncStatus.TABLES_NOT_CREATED
                pushMonthLocked(userId, ym)
            }
        }

    suspend fun pushDefaultsToCloud(userId: String): CloudSyncStatus =
        withContext(Dispatchers.IO) {
            if (userId.isBlank()) return@withContext CloudSyncStatus.FAILED
            syncMutex.withLock {
                if (cloudTablesUnavailable) return@withLock CloudSyncStatus.TABLES_NOT_CREATED
                pushDefaultsLocked(userId)
            }
        }

    suspend fun pushVacationsToCloud(userId: String): CloudSyncStatus =
        withContext(Dispatchers.IO) {
            if (userId.isBlank()) return@withContext CloudSyncStatus.FAILED
            syncMutex.withLock {
                if (cloudTablesUnavailable) return@withLock CloudSyncStatus.TABLES_NOT_CREATED
                pushVacationsLocked(userId)
            }
        }

    suspend fun pushAllPendingToCloud(userId: String): CloudSyncStatus =
        withContext(Dispatchers.IO) {
            if (userId.isBlank()) return@withContext CloudSyncStatus.FAILED
            syncMutex.withLock {
                cloudTablesUnavailable = false
                val pending = readPendingQueueLocal(userId)
                var sawMissingTables = false

                for (key in pending.pendingMonths.toList()) {
                    val ym = runCatching { YearMonth.parse(key) }.getOrNull() ?: continue
                    if (pushMonthLocked(userId, ym) == CloudSyncStatus.TABLES_NOT_CREATED) {
                        sawMissingTables = true
                    }
                }
                if (pending.pendingVacations) {
                    if (pushVacationsLocked(userId) == CloudSyncStatus.TABLES_NOT_CREATED) {
                        sawMissingTables = true
                    }
                }
                if (pending.pendingDefaults) {
                    if (pushDefaultsLocked(userId) == CloudSyncStatus.TABLES_NOT_CREATED) {
                        sawMissingTables = true
                    }
                }

                val remaining = readPendingQueueLocal(userId)
                when {
                    !remaining.hasPending -> CloudSyncStatus.SUCCESS
                    sawMissingTables || cloudTablesUnavailable -> CloudSyncStatus.TABLES_NOT_CREATED
                    else -> CloudSyncStatus.FAILED
                }
            }
        }

    private suspend fun pushMonthLocked(userId: String, ym: YearMonth): CloudSyncStatus {
        val month = readMonthLocal(userId, ym)
        val result = runCatching {
            if (month.days.isEmpty()) {
                supabase.from("time_records").delete {
                    filter {
                        eq("user_id", userId)
                        eq("year", ym.year)
                        eq("month", ym.monthValue)
                    }
                }
            } else {
                val rows = month.days.map { d ->
                    TimeRecordRow(
                        id = "${userId}_${ym.year}_${ym.monthValue}_${d.day}",
                        userId = userId,
                        year = ym.year,
                        month = ym.monthValue,
                        day = d.day,
                        entrada = d.entrada,
                        almocoInicio = d.almocoInicio,
                        almocoFim = d.almocoFim,
                        saida = d.saida,
                        dayType = CloudDayTypeCodec.encode(d.type, d.ignoreAutoHoliday),
                        observacao = d.observacao
                    )
                }
                supabase.from("time_records").upsert(rows)

                val localDays = month.days.map { it.day }.toSet()
                val remoteRows = supabase.from("time_records")
                    .select(columns = Columns.list("day")) {
                        filter {
                            eq("user_id", userId)
                            eq("year", ym.year)
                            eq("month", ym.monthValue)
                        }
                    }
                    .decodeList<RemoteDayOnly>()

                val staleDays = remoteRows.map { it.day }.filter { it !in localDays }
                if (staleDays.isNotEmpty()) {
                    supabase.from("time_records").delete {
                        filter {
                            eq("user_id", userId)
                            eq("year", ym.year)
                            eq("month", ym.monthValue)
                            isIn("day", staleDays)
                        }
                    }
                }
            }
        }

        return result.fold(
            onSuccess = {
                lastSyncError = null
                val queue = readPendingQueueLocal(userId)
                writePendingQueueLocal(userId, queue.copy(pendingMonths = queue.pendingMonths - monthKey(ym)))
                CloudSyncStatus.SUCCESS
            },
            onFailure = { err ->
                lastSyncError = err.localizedMessage ?: err.message
                if (isMissingTableError(err)) {
                    cloudTablesUnavailable = true
                    CloudSyncStatus.TABLES_NOT_CREATED
                } else {
                    CloudSyncStatus.FAILED
                }
            }
        )
    }

    private suspend fun pushVacationsLocked(userId: String): CloudSyncStatus {
        val config = readVacationsLocal(userId)
        val result = runCatching {
            if (config.periods.isEmpty()) {
                supabase.from("vacations").delete {
                    filter { eq("user_id", userId) }
                }
            } else {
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
                supabase.from("vacations").upsert(rows)

                val localIds = config.periods.map { it.id }.toSet()
                val remoteRows = supabase.from("vacations")
                    .select(columns = Columns.list("id")) {
                        filter { eq("user_id", userId) }
                    }
                    .decodeList<RemoteIdOnly>()

                val staleIds = remoteRows.map { it.id }.filter { it !in localIds }
                if (staleIds.isNotEmpty()) {
                    supabase.from("vacations").delete {
                        filter {
                            eq("user_id", userId)
                            isIn("id", staleIds)
                        }
                    }
                }
            }

            runCatching {
                supabase.from("profiles").update({
                    set("annual_vacation_days", config.annualAllowanceDays)
                }) {
                    filter { eq("id", userId) }
                }
            }
        }

        return result.fold(
            onSuccess = {
                lastSyncError = null
                val queue = readPendingQueueLocal(userId)
                writePendingQueueLocal(userId, queue.copy(pendingVacations = false))
                CloudSyncStatus.SUCCESS
            },
            onFailure = { err ->
                lastSyncError = err.localizedMessage ?: err.message
                if (isMissingTableError(err)) {
                    cloudTablesUnavailable = true
                    CloudSyncStatus.TABLES_NOT_CREATED
                } else {
                    CloudSyncStatus.FAILED
                }
            }
        )
    }

    private suspend fun pushDefaultsLocked(userId: String): CloudSyncStatus {
        val defaults = readDefaultsLocal(userId)
        val result = runCatching {
            supabase.from("profiles").update({
                set("default_entrada", defaults.entrada)
                set("default_almoco_inicio", defaults.almocoInicio)
                set("default_almoco_fim", defaults.almocoFim)
                set("default_saida", defaults.saida)
            }) {
                filter { eq("id", userId) }
            }
        }

        return result.fold(
            onSuccess = {
                lastSyncError = null
                val queue = readPendingQueueLocal(userId)
                writePendingQueueLocal(userId, queue.copy(pendingDefaults = false))
                CloudSyncStatus.SUCCESS
            },
            onFailure = { err ->
                lastSyncError = err.localizedMessage ?: err.message
                if (isMissingTableError(err)) {
                    cloudTablesUnavailable = true
                    CloudSyncStatus.TABLES_NOT_CREATED
                } else {
                    CloudSyncStatus.FAILED
                }
            }
        )
    }

    /**
     * Baixa os registros do ano, férias e configurações do Supabase para o dispositivo local,
     * preservando sempre itens com envio pendente na fila offline.
     */
    suspend fun pullFromCloud(
        userId: String,
        year: Int,
        forceRetry: Boolean = false
    ): CloudSyncStatus = withContext(Dispatchers.IO) {
        if (userId.isBlank()) return@withContext CloudSyncStatus.FAILED
        syncMutex.withLock {
            if (forceRetry) cloudTablesUnavailable = false
            if (cloudTablesUnavailable) return@withLock CloudSyncStatus.TABLES_NOT_CREATED

            val pending = readPendingQueueLocal(userId)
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

                val grouped = remoteRows.groupBy { it.month }
                for (monthNum in 1..12) {
                    val ym = YearMonth.of(year, monthNum)
                    if (monthKey(ym) in pending.pendingMonths) continue

                    val decodedDays = grouped[monthNum].orEmpty().map { r ->
                        val (parsedType, ignoreAuto) = CloudDayTypeCodec.decode(r.dayType)
                        DayRecord(
                            day = r.day,
                            entrada = r.entrada,
                            almocoInicio = r.almocoInicio,
                            almocoFim = r.almocoFim,
                            saida = r.saida,
                            observacao = r.observacao,
                            type = parsedType,
                            ignoreAutoHoliday = ignoreAuto
                        )
                    }.sortedBy { it.day }

                    val cleanMonth = MonthRecord(year, monthNum, decodedDays)
                    monthFile(userId, ym).writeText(json.encodeToString(cleanMonth), Charsets.UTF_8)
                }
            }.onFailure { err ->
                if (isMissingTableError(err)) missingTables = true
            }

            val vacationsResult = if (!missingTables && !pending.pendingVacations) {
                runCatching {
                    val remoteVacations = supabase.from("vacations")
                        .select {
                            filter { eq("user_id", userId) }
                        }
                        .decodeList<VacationRow>()

                    val localCfg = readVacationsLocal(userId)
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
                }.onFailure { err ->
                    if (isMissingTableError(err)) missingTables = true
                }
            } else {
                Result.success(Unit)
            }

            if (!missingTables && (!pending.pendingDefaults || !pending.pendingVacations)) {
                runCatching {
                    val profileRow = supabase.from("profiles")
                        .select {
                            filter { eq("id", userId) }
                        }
                        .decodeSingleOrNull<ProfileRow>()

                    if (profileRow != null) {
                        if (!pending.pendingDefaults) {
                            val defaults = DefaultTimes(
                                entrada = profileRow.defaultEntrada,
                                almocoInicio = profileRow.defaultAlmocoInicio,
                                almocoFim = profileRow.defaultAlmocoFim,
                                saida = profileRow.defaultSaida
                            )
                            defaultsFile(userId).writeText(json.encodeToString(defaults), Charsets.UTF_8)
                        }
                        if (!pending.pendingVacations) {
                            val localCfg = readVacationsLocal(userId)
                            if (localCfg.annualAllowanceDays != profileRow.annualVacationDays) {
                                vacationsFile(userId).writeText(
                                    json.encodeToString(localCfg.copy(annualAllowanceDays = profileRow.annualVacationDays)),
                                    Charsets.UTF_8
                                )
                            }
                        }
                    }
                }.onFailure { err ->
                    if (isMissingTableError(err)) missingTables = true
                }
            }

            if (missingTables) {
                cloudTablesUnavailable = true
                return@withLock CloudSyncStatus.TABLES_NOT_CREATED
            }

            if (recordsResult.isSuccess || vacationsResult.isSuccess) {
                CloudSyncStatus.SUCCESS
            } else {
                CloudSyncStatus.FAILED
            }
        }
    }

    private fun isMissingTableError(err: Throwable): Boolean {
        val msg = err.message.orEmpty()
        return msg.contains("404") || msg.contains("PGRST205") || msg.contains("Could not find the table", ignoreCase = true)
    }
}
