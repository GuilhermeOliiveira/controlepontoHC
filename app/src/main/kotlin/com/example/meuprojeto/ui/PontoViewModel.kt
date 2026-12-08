package com.example.meuprojeto.ui

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.meuprojeto.data.BrazilSpHolidays
import com.example.meuprojeto.data.CloudSyncStatus
import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.MonthBalanceSummary
import com.example.meuprojeto.data.MonthRecord
import com.example.meuprojeto.data.NetworkMonitor
import com.example.meuprojeto.data.OvertimeCycleSummary
import com.example.meuprojeto.data.PendingSyncQueue
import com.example.meuprojeto.data.PontoRepository
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.data.TurnstileCsvImporter
import com.example.meuprojeto.data.TurnstileImportPreview
import com.example.meuprojeto.data.VacationConfig
import com.example.meuprojeto.data.VacationPeriod
import com.example.meuprojeto.data.XlsxExporter
import com.example.meuprojeto.data.XlsxImportPreview
import com.example.meuprojeto.data.XlsxImporter
import com.example.meuprojeto.data.YearOvertimeSummary
import com.example.meuprojeto.notifications.PontoReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Estado consolidado das abas Ponto, Horas Extras, Férias, Perfil e estado da fila de sincronização.
 */
data class PontoUiState(
    val userId: String = "",
    val selectedMonth: YearMonth = YearMonth.now(),
    val month: MonthRecord = MonthRecord(selectedMonth.year, selectedMonth.monthValue),
    val defaults: DefaultTimes = DefaultTimes(),
    val vacations: VacationConfig = VacationConfig(),
    val today: LocalDate = LocalDate.now(),
    val monthSummary: MonthBalanceSummary = TimeUtils.computeMonthSummary(month, defaults, vacations.periods),
    val selectedOvertimeYear: Int = YearMonth.now().year,
    val yearMonths: Map<Int, MonthRecord> = emptyMap(),
    val yearSummary: YearOvertimeSummary = TimeUtils.computeYearSummary(selectedOvertimeYear, emptyMap(), defaults, vacations.periods),
    val currentOvertimeCycle: OvertimeCycleSummary = TimeUtils.computeOvertimeCycleSummary(
        TimeUtils.overtimeCycleForDate(today),
        { null },
        defaults,
        vacations.periods,
        today
    ),
    val yearOvertimeCycles: List<OvertimeCycleSummary> = TimeUtils.overtimeCyclesForYear(selectedOvertimeYear).map {
        TimeUtils.computeOvertimeCycleSummary(it, { null }, defaults, vacations.periods, today)
    },
    val isSyncing: Boolean = false,
    val isOnline: Boolean = true,
    val hasPendingSync: Boolean = false,
    val pendingChangesCount: Int = 0,
    val turnstileImportPreview: TurnstileImportPreview? = null,
    val xlsxImportPreview: XlsxImportPreview? = null,
    val remindersEnabled: Boolean = true
)

/**
 * ViewModel principal que coordena registros diários, limite de 10h, feriados editáveis BR/SP,
 * banco de horas mensal/anual, controle de férias, sincronização em tempo real com fila offline
 * e exportação `.xlsx`.
 */
class PontoViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PontoRepository(application)
    private val networkMonitor = NetworkMonitor(application)
    private val brDateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private val _uiState = MutableStateFlow(PontoUiState(isOnline = networkMonitor.isOnline.value))
    val uiState: StateFlow<PontoUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var currentUserId: String = ""
    private val syncedYears = mutableSetOf<Int>()
    private val inFlightGenerations = mutableMapOf<String, Long>()
    private var nextGenId: Long = 0L

    init {
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                _uiState.value = _uiState.value.copy(isOnline = online)
            }
        }
    }

    override fun onCleared() {
        networkMonitor.unregister()
        super.onCleared()
    }

    fun bindUser(userId: String) {
        if (userId == currentUserId && _uiState.value.userId == userId) return
        currentUserId = userId
        syncedYears.clear()
        inFlightGenerations.clear()
        _uiState.value = _uiState.value.copy(
            turnstileImportPreview = null,
            xlsxImportPreview = null,
            remindersEnabled = PontoReminderScheduler.isEnabled(getApplication())
        )
        viewModelScope.launch {
            reloadAll(syncCloud = false)
            if (userId.isNotBlank() && networkMonitor.checkOnlineNow()) {
                reloadAll(syncCloud = true)
            }
        }
    }

    fun onAppResumed() {
        if (currentUserId.isBlank() || _uiState.value.isSyncing) return
        if (!networkMonitor.checkOnlineNow()) return
        viewModelScope.launch {
            pullCurrentYearsFromCloud()
            reloadAll(syncCloud = false)
        }
    }

    private suspend fun pullCurrentYearsFromCloud() {
        val overtimeYear = _uiState.value.selectedOvertimeYear
        val monthYear = _uiState.value.selectedMonth.year
        val today = LocalDate.now()
        val adjacentCycleYear = when {
            today.monthValue == 1 -> today.year - 1
            today.monthValue >= 10 -> today.year + 1
            else -> null
        }
        val yearsToPull = linkedSetOf(
            overtimeYear,
            overtimeYear + 1,
            monthYear,
            today.year
        ).apply {
            if (adjacentCycleYear != null) add(adjacentCycleYear)
        }
        for (y in yearsToPull) {
            val st = repository.pullFromCloud(currentUserId, y)
            if (st == CloudSyncStatus.SUCCESS) syncedYears.add(y)
        }
    }

    private suspend fun loadCycleMonthsLookup(
        userId: String,
        years: Set<Int>
    ): (YearMonth) -> MonthRecord? {
        val loadedByYear = mutableMapOf<Int, Map<Int, MonthRecord>>()
        for (y in years) {
            loadedByYear[y] = repository.loadYear(userId, y)
        }
        return { ym -> loadedByYear[ym.year]?.get(ym.monthValue) }
    }

    private suspend fun reloadAll(syncCloud: Boolean) {
        val today = LocalDate.now()
        val ym = _uiState.value.selectedMonth
        val overtimeYear = _uiState.value.selectedOvertimeYear

        if (syncCloud && currentUserId.isNotBlank()) {
            _uiState.value = _uiState.value.copy(isSyncing = true)
            pullCurrentYearsFromCloud()
        }

        val defaults = repository.loadDefaults(currentUserId)
        val vacations = repository.loadVacations(currentUserId)
        val month = repository.load(currentUserId, ym)
        val yearMonths = repository.loadYear(currentUserId, overtimeYear)
        val cycleLookup = loadCycleMonthsLookup(
            currentUserId,
            setOf(today.year - 1, today.year, today.year + 1, overtimeYear, overtimeYear + 1)
        )
        val currentCycle = TimeUtils.computeOvertimeCycleSummary(
            TimeUtils.overtimeCycleForDate(today),
            cycleLookup,
            defaults,
            vacations.periods,
            today
        )
        val yearCycles = TimeUtils.overtimeCyclesForYear(overtimeYear).map {
            TimeUtils.computeOvertimeCycleSummary(it, cycleLookup, defaults, vacations.periods, today)
        }
        val pending = repository.loadPendingQueue(currentUserId)
        val pendingCount = visiblePendingCount(pending, inFlightGenerations.keys)

        _uiState.value = PontoUiState(
            userId = currentUserId,
            selectedMonth = ym,
            month = month,
            defaults = defaults,
            vacations = vacations,
            today = today,
            monthSummary = TimeUtils.computeMonthSummary(month, defaults, vacations.periods),
            selectedOvertimeYear = overtimeYear,
            yearMonths = yearMonths,
            yearSummary = TimeUtils.computeYearSummary(overtimeYear, yearMonths, defaults, vacations.periods),
            currentOvertimeCycle = currentCycle,
            yearOvertimeCycles = yearCycles,
            isSyncing = false,
            isOnline = networkMonitor.checkOnlineNow(),
            hasPendingSync = pendingCount > 0,
            pendingChangesCount = pendingCount,
            turnstileImportPreview = _uiState.value.turnstileImportPreview,
            xlsxImportPreview = _uiState.value.xlsxImportPreview,
            remindersEnabled = PontoReminderScheduler.isEnabled(getApplication())
        )
        if (currentUserId.isNotBlank()) {
            PontoReminderScheduler.scheduleAll(getApplication(), currentUserId, defaults, vacations.periods)
        }
    }

    /**
     * Envia todas as alterações pendentes salvas na memória do celular para a nuvem.
     */
    fun pushPendingChanges() {
        if (currentUserId.isBlank()) return
        viewModelScope.launch {
            if (!networkMonitor.checkOnlineNow()) {
                _uiState.value = _uiState.value.copy(isOnline = false)
                _messages.emit("Sem conexão com a internet no momento. Suas alterações seguem salvas na memória do celular.")
                return@launch
            }
            _uiState.value = _uiState.value.copy(isSyncing = true)
            val status = repository.pushAllPendingToCloud(currentUserId)
            reloadAll(syncCloud = false)
            _messages.emit(
                when (status) {
                    CloudSyncStatus.SUCCESS -> "Alterações enviadas com sucesso!"
                    CloudSyncStatus.TABLES_NOT_CREATED ->
                        "Tabelas não criadas no servidor (404). Execute supabase_schema.sql no SQL Editor."
                    CloudSyncStatus.FAILED -> {
                        val detail = repository.lastSyncError?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        "Falha ao enviar para a nuvem$detail. Suas alterações continuam salvas no celular."
                    }
                }
            )
        }
    }

    fun previousMonth() {
        switchMonth(_uiState.value.selectedMonth.minusMonths(1))
    }

    fun nextMonth() {
        switchMonth(_uiState.value.selectedMonth.plusMonths(1))
    }

    fun jumpToCurrentMonth() {
        switchMonth(YearMonth.now())
    }

    fun selectMonth(ym: YearMonth) {
        switchMonth(ym)
    }

    private fun switchMonth(ym: YearMonth) {
        viewModelScope.launch {
            if (currentUserId.isNotBlank() && ym.year !in syncedYears && networkMonitor.checkOnlineNow()) {
                val st = repository.pullFromCloud(currentUserId, ym.year)
                if (st == CloudSyncStatus.SUCCESS) syncedYears.add(ym.year)
            }
            val loaded = repository.load(currentUserId, ym)
            val defaults = repository.loadDefaults(currentUserId)
            val vacations = repository.loadVacations(currentUserId)
            val today = LocalDate.now()
            val overtimeYear = _uiState.value.selectedOvertimeYear
            val yearMonths = repository.loadYear(currentUserId, overtimeYear)
            val cycleLookup = loadCycleMonthsLookup(
                currentUserId,
                setOf(today.year - 1, today.year, today.year + 1, overtimeYear, overtimeYear + 1)
            )
            val pending = repository.loadPendingQueue(currentUserId)
            val pendingCount = visiblePendingCount(pending, inFlightGenerations.keys)

            _uiState.value = _uiState.value.copy(
                selectedMonth = ym,
                month = loaded,
                defaults = defaults,
                vacations = vacations,
                today = today,
                monthSummary = TimeUtils.computeMonthSummary(loaded, defaults, vacations.periods),
                yearMonths = yearMonths,
                yearSummary = TimeUtils.computeYearSummary(overtimeYear, yearMonths, defaults, vacations.periods),
                currentOvertimeCycle = TimeUtils.computeOvertimeCycleSummary(
                    TimeUtils.overtimeCycleForDate(today),
                    cycleLookup,
                    defaults,
                    vacations.periods,
                    today
                ),
                yearOvertimeCycles = TimeUtils.overtimeCyclesForYear(overtimeYear).map {
                    TimeUtils.computeOvertimeCycleSummary(it, cycleLookup, defaults, vacations.periods, today)
                },
                isOnline = networkMonitor.checkOnlineNow(),
                hasPendingSync = pendingCount > 0,
                pendingChangesCount = pendingCount
            )
        }
    }

    fun selectOvertimeYear(year: Int) {
        viewModelScope.launch {
            if (currentUserId.isNotBlank() && year !in syncedYears && networkMonitor.checkOnlineNow()) {
                val st = repository.pullFromCloud(currentUserId, year)
                if (st == CloudSyncStatus.SUCCESS) syncedYears.add(year)
            }
            if (currentUserId.isNotBlank() && (year + 1) !in syncedYears && networkMonitor.checkOnlineNow()) {
                val st = repository.pullFromCloud(currentUserId, year + 1)
                if (st == CloudSyncStatus.SUCCESS) syncedYears.add(year + 1)
            }
            val state = _uiState.value
            val today = LocalDate.now()
            val yearMonths = repository.loadYear(currentUserId, year)
            val cycleLookup = loadCycleMonthsLookup(
                currentUserId,
                setOf(today.year - 1, today.year, today.year + 1, year, year + 1)
            )
            val pending = repository.loadPendingQueue(currentUserId)
            val pendingCount = visiblePendingCount(pending, inFlightGenerations.keys)
            _uiState.value = state.copy(
                selectedOvertimeYear = year,
                yearMonths = yearMonths,
                yearSummary = TimeUtils.computeYearSummary(year, yearMonths, state.defaults, state.vacations.periods),
                yearOvertimeCycles = TimeUtils.overtimeCyclesForYear(year).map {
                    TimeUtils.computeOvertimeCycleSummary(it, cycleLookup, state.defaults, state.vacations.periods, today)
                },
                hasPendingSync = pendingCount > 0,
                pendingChangesCount = pendingCount
            )
        }
    }

    /**
     * Registra o horário atual no próximo campo vazio do dia de hoje
     * na ordem: Entrada -> Início do Almoço -> Fim do Almoço -> Saída.
     */
    fun punchNow() {
        viewModelScope.launch {
            val nowDate = LocalDate.now()
            val nowTime = LocalTime.now().truncatedTo(ChronoUnit.MINUTES)
            val formattedTime = TimeUtils.format(nowTime)
            val targetYm = YearMonth.from(nowDate)

            val currentMonthRecord = if (_uiState.value.selectedMonth == targetYm) {
                _uiState.value.month
            } else {
                repository.load(currentUserId, targetYm)
            }

            val day = nowDate.dayOfMonth
            val existing = currentMonthRecord.days.find { it.day == day } ?: DayRecord(day = day)

            val (updated, label) = when {
                existing.entrada.isNullOrBlank() ->
                    existing.copy(entrada = formattedTime) to "Entrada"
                existing.almocoInicio.isNullOrBlank() ->
                    existing.copy(almocoInicio = formattedTime) to "Início do Almoço"
                existing.almocoFim.isNullOrBlank() ->
                    existing.copy(almocoFim = formattedTime) to "Fim do Almoço"
                existing.saida.isNullOrBlank() ->
                    existing.copy(saida = formattedTime) to "Saída"
                else -> {
                    _messages.emit("Todos os 4 horários de hoje já estão preenchidos.")
                    return@launch
                }
            }

            val newMonth = upsertDay(currentMonthRecord, updated)
            saveAndTrySyncMonth(newMonth)
            refreshSummaries(selectedMonth = targetYm, month = newMonth, today = nowDate)

            val limitNotice = if (TimeUtils.exceedsDailyLimit(updated)) {
                " (limite máximo de 10:00 diárias aplicado)"
            } else {
                ""
            }
            _messages.emit("$label registrada às $formattedTime$limitNotice")
        }
    }

    fun updateDay(record: DayRecord) {
        viewModelScope.launch {
            if (TimeUtils.exceedsDailyLimit(record)) {
                _messages.emit("Máximo permitido é de 10:00 horas diárias. Ajuste os horários.")
                return@launch
            }

            val state = _uiState.value
            val date = state.selectedMonth.atDay(record.day)
            val autoHoliday = BrazilSpHolidays.holidayOn(date)
            val normalized = if (autoHoliday == null) {
                record.copy(ignoreAutoHoliday = false)
            } else {
                record
            }

            val newMonth = applyNormalizedDay(state.month, normalized)
            saveAndTrySyncMonth(newMonth)
            refreshSummaries(month = newMonth)
        }
    }

    /**
     * Remove um feriado automático ou manual de [date], permitindo ao usuário corrigir datas
     * ou trabalhar normalmente naquela data.
     */
    fun removeAutoHoliday(date: LocalDate) {
        viewModelScope.launch {
            val ym = YearMonth.from(date)
            val monthRecord = if (ym == _uiState.value.selectedMonth) {
                _uiState.value.month
            } else {
                repository.load(currentUserId, ym)
            }

            val autoHoliday = BrazilSpHolidays.holidayOn(date)
            val existing = monthRecord.days.find { it.day == date.dayOfMonth }
                ?: DayRecord(day = date.dayOfMonth)

            val trimmedObs = existing.observacao.trim()
            val shouldClearObs = existing.type == DayType.FERIADO ||
                (autoHoliday != null && trimmedObs.equals(autoHoliday.name, ignoreCase = true)) ||
                trimmedObs.equals("Feriado", ignoreCase = true)

            val updatedRecord = existing.copy(
                type = DayType.NORMAL,
                ignoreAutoHoliday = autoHoliday != null,
                observacao = if (shouldClearObs) "" else existing.observacao
            )

            val newMonth = applyNormalizedDay(monthRecord, updatedRecord)
            saveAndTrySyncMonth(newMonth)
            if (ym == _uiState.value.selectedMonth) {
                refreshSummaries(month = newMonth)
            } else {
                refreshSummaries()
            }
            _messages.emit("Feriado removido de ${date.format(brDateFmt)}.")
        }
    }

    /**
     * Restaura o feriado automático em [date] caso tenha sido removido manualmente.
     */
    fun restoreAutoHoliday(date: LocalDate) {
        viewModelScope.launch {
            val ym = YearMonth.from(date)
            val monthRecord = if (ym == _uiState.value.selectedMonth) {
                _uiState.value.month
            } else {
                repository.load(currentUserId, ym)
            }

            val existing = monthRecord.days.find { it.day == date.dayOfMonth } ?: return@launch
            val updatedRecord = existing.copy(
                ignoreAutoHoliday = false,
                type = if (existing.type == DayType.FERIADO) DayType.NORMAL else existing.type
            )
            val newMonth = applyNormalizedDay(monthRecord, updatedRecord)
            saveAndTrySyncMonth(newMonth)
            if (ym == _uiState.value.selectedMonth) {
                refreshSummaries(month = newMonth)
            } else {
                refreshSummaries()
            }
            _messages.emit("Feriado restaurado em ${date.format(brDateFmt)}.")
        }
    }

    /**
     * Move um feriado de [fromDate] para [toDate], removendo-o da data original e aplicando-o na nova data.
     */
    fun moveHoliday(fromDate: LocalDate, toDate: LocalDate, holidayName: String) {
        viewModelScope.launch {
            if (fromDate == toDate) {
                _messages.emit("Escolha uma data diferente para mover o feriado.")
                return@launch
            }

            val fromYm = YearMonth.from(fromDate)
            val toYm = YearMonth.from(toDate)
            val selectedYm = _uiState.value.selectedMonth
            val cleanName = holidayName.trim().ifBlank { "Feriado" }

            fun clearSourceDay(monthRecord: MonthRecord): MonthRecord {
                val autoFrom = BrazilSpHolidays.holidayOn(fromDate)
                val existingFrom = monthRecord.days.find { it.day == fromDate.dayOfMonth }
                    ?: DayRecord(day = fromDate.dayOfMonth)
                val obsFrom = existingFrom.observacao.trim()
                val shouldClearObs = existingFrom.type == DayType.FERIADO ||
                    obsFrom.equals(cleanName, ignoreCase = true) ||
                    (autoFrom != null && obsFrom.equals(autoFrom.name, ignoreCase = true)) ||
                    obsFrom.equals("Feriado", ignoreCase = true)

                val cleared = existingFrom.copy(
                    type = DayType.NORMAL,
                    ignoreAutoHoliday = autoFrom != null,
                    observacao = if (shouldClearObs) "" else existingFrom.observacao
                )
                return applyNormalizedDay(monthRecord, cleared)
            }

            fun applyTargetDay(monthRecord: MonthRecord): MonthRecord {
                val existingTo = monthRecord.days.find { it.day == toDate.dayOfMonth }
                    ?: DayRecord(day = toDate.dayOfMonth)
                val updatedTo = existingTo.copy(
                    type = DayType.FERIADO,
                    ignoreAutoHoliday = false,
                    observacao = cleanName
                )
                return applyNormalizedDay(monthRecord, updatedTo)
            }

            if (fromYm == toYm) {
                val baseMonth = if (fromYm == selectedYm) _uiState.value.month else repository.load(currentUserId, fromYm)
                val newMonth = applyTargetDay(clearSourceDay(baseMonth))
                saveAndTrySyncMonth(newMonth)
                if (fromYm == selectedYm) {
                    refreshSummaries(month = newMonth)
                } else {
                    refreshSummaries()
                }
            } else {
                val fromBase = if (fromYm == selectedYm) _uiState.value.month else repository.load(currentUserId, fromYm)
                val toBase = if (toYm == selectedYm) _uiState.value.month else repository.load(currentUserId, toYm)
                val newFrom = clearSourceDay(fromBase)
                val newTo = applyTargetDay(toBase)
                saveAndTrySyncMonth(newFrom)
                saveAndTrySyncMonth(newTo)
                when (selectedYm) {
                    fromYm -> refreshSummaries(month = newFrom)
                    toYm -> refreshSummaries(month = newTo)
                    else -> refreshSummaries()
                }
            }

            _messages.emit("Feriado \"$cleanName\" movido para ${toDate.format(brDateFmt)}.")
        }
    }

    fun fillAllWeekdaysWithDefault() {
        viewModelScope.launch {
            val state = _uiState.value
            val ym = state.selectedMonth
            val defaults = state.defaults
            val autoHolidays = BrazilSpHolidays.holidaysForMonth(ym)
            val byDay = state.month.days.associateBy { it.day }.toMutableMap()
            var count = 0

            for (day in 1..ym.lengthOfMonth()) {
                val date = ym.atDay(day)
                val dow = date.dayOfWeek
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) continue

                val existing = byDay[day]
                val activeHoliday = TimeUtils.effectiveAutoHoliday(existing, autoHolidays[day])
                if (activeHoliday != null) continue
                if (state.vacations.periods.any { it.contains(date) }) continue
                if (existing != null && existing.type != DayType.NORMAL) continue

                val allTimesEmpty = existing == null || (
                    existing.entrada.isNullOrBlank() &&
                        existing.almocoInicio.isNullOrBlank() &&
                        existing.almocoFim.isNullOrBlank() &&
                        existing.saida.isNullOrBlank()
                    )
                val noObs = existing == null || existing.observacao.isBlank()

                if (allTimesEmpty && noObs) {
                    byDay[day] = DayRecord(
                        day = day,
                        entrada = defaults.entrada,
                        almocoInicio = defaults.almocoInicio,
                        almocoFim = defaults.almocoFim,
                        saida = defaults.saida,
                        type = DayType.NORMAL,
                        ignoreAutoHoliday = existing?.ignoreAutoHoliday ?: false
                    )
                    count++
                }
            }

            val newMonth = state.month.copy(days = byDay.values.sortedBy { it.day })
            saveAndTrySyncMonth(newMonth)
            refreshSummaries(month = newMonth)
            _messages.emit(
                if (count > 0) "$count dias úteis preenchidos (feriados BR/SP e férias ignorados)."
                else "Nenhum dia útil elegível vazio para preencher."
            )
        }
    }

    fun saveDefaults(defaults: DefaultTimes) {
        viewModelScope.launch {
            val probe = DayRecord(1, defaults.entrada, defaults.almocoInicio, defaults.almocoFim, defaults.saida)
            if (TimeUtils.exceedsDailyLimit(probe)) {
                _messages.emit("A jornada padrão não pode ultrapassar 10:00 diárias.")
                return@launch
            }
            val userIdSnapshot = currentUserId
            val onlineNow = userIdSnapshot.isNotBlank() && networkMonitor.checkOnlineNow()
            if (onlineNow) {
                val syncKey = "defaults"
                val gen = ++nextGenId
                inFlightGenerations[syncKey] = gen
                repository.saveDefaultsLocal(userIdSnapshot, defaults)
                refreshSummaries(defaults = defaults)
                _messages.emit("Horários padrão salvos.")
                viewModelScope.launch {
                    repository.pushDefaultsToCloud(userIdSnapshot)
                    if (inFlightGenerations[syncKey] == gen) {
                        inFlightGenerations.remove(syncKey)
                    }
                    if (userIdSnapshot == currentUserId) {
                        applyPendingFlags(repository.loadPendingQueue(userIdSnapshot))
                    }
                }
            } else {
                val pendingAfterSave = repository.saveDefaultsLocal(userIdSnapshot, defaults)
                applyPendingFlags(pendingAfterSave)
                refreshSummaries(defaults = defaults)
                _messages.emit("Horários padrão salvos.")
            }
            PontoReminderScheduler.scheduleAll(
                getApplication(),
                userIdSnapshot,
                defaults,
                _uiState.value.vacations.periods
            )
        }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            PontoReminderScheduler.setEnabled(getApplication(), enabled)
            if (enabled) {
                PontoReminderScheduler.scheduleAll(
                    getApplication(),
                    currentUserId.ifBlank { null },
                    _uiState.value.defaults,
                    _uiState.value.vacations.periods
                )
                _messages.emit("Lembretes ativados (5 min antes da entrada e saída padrão).")
            } else {
                PontoReminderScheduler.cancelAll(getApplication())
                _messages.emit("Lembretes de ponto desativados.")
            }
            _uiState.value = _uiState.value.copy(remindersEnabled = enabled)
        }
    }

    fun addOrUpdateVacation(period: VacationPeriod) {
        viewModelScope.launch {
            val state = _uiState.value
            val updatedPeriods = (state.vacations.periods.filterNot { it.id == period.id } + period)
                .sortedBy { it.startDate }
            val updatedConfig = state.vacations.copy(periods = updatedPeriods)
            saveAndTrySyncVacations(updatedConfig)
            refreshSummaries(vacations = updatedConfig)
            PontoReminderScheduler.scheduleAll(getApplication(), currentUserId, state.defaults, updatedPeriods)
            _messages.emit("Período de férias salvo.")
        }
    }

    fun deleteVacation(periodId: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val updatedPeriods = state.vacations.periods.filterNot { it.id == periodId }
            val updatedConfig = state.vacations.copy(
                periods = updatedPeriods
            )
            saveAndTrySyncVacations(updatedConfig)
            refreshSummaries(vacations = updatedConfig)
            PontoReminderScheduler.scheduleAll(getApplication(), currentUserId, state.defaults, updatedPeriods)
            _messages.emit("Período de férias removido.")
        }
    }

    fun updateAnnualVacationAllowance(days: Int) {
        viewModelScope.launch {
            val clamped = days.coerceIn(1, 60)
            val updatedConfig = _uiState.value.vacations.copy(annualAllowanceDays = clamped)
            saveAndTrySyncVacations(updatedConfig)
            refreshSummaries(vacations = updatedConfig)
            _messages.emit("Saldo anual de férias atualizado para $clamped dias.")
        }
    }

    private suspend fun saveAndTrySyncMonth(month: MonthRecord) {
        val userIdSnapshot = currentUserId
        val ym = YearMonth.of(month.year, month.month)
        val syncKey = "month:%04d-%02d".format(ym.year, ym.monthValue)
        if (userIdSnapshot.isNotBlank() && networkMonitor.checkOnlineNow()) {
            val gen = ++nextGenId
            inFlightGenerations[syncKey] = gen
            repository.saveMonthLocal(userIdSnapshot, month)
            viewModelScope.launch {
                repository.pushMonthToCloud(userIdSnapshot, ym)
                if (inFlightGenerations[syncKey] == gen) {
                    inFlightGenerations.remove(syncKey)
                }
                if (userIdSnapshot == currentUserId) {
                    applyPendingFlags(repository.loadPendingQueue(userIdSnapshot))
                }
            }
        } else {
            val pendingAfterSave = repository.saveMonthLocal(userIdSnapshot, month)
            applyPendingFlags(pendingAfterSave)
        }
    }

    private suspend fun saveAndTrySyncVacations(config: VacationConfig) {
        val userIdSnapshot = currentUserId
        val syncKey = "vacations"
        if (userIdSnapshot.isNotBlank() && networkMonitor.checkOnlineNow()) {
            val gen = ++nextGenId
            inFlightGenerations[syncKey] = gen
            repository.saveVacationsLocal(userIdSnapshot, config)
            viewModelScope.launch {
                repository.pushVacationsToCloud(userIdSnapshot)
                if (inFlightGenerations[syncKey] == gen) {
                    inFlightGenerations.remove(syncKey)
                }
                if (userIdSnapshot == currentUserId) {
                    applyPendingFlags(repository.loadPendingQueue(userIdSnapshot))
                }
            }
        } else {
            val pendingAfterSave = repository.saveVacationsLocal(userIdSnapshot, config)
            applyPendingFlags(pendingAfterSave)
        }
    }

    private fun applyPendingFlags(pending: PendingSyncQueue) {
        val pendingCount = visiblePendingCount(pending, inFlightGenerations.keys)
        _uiState.value = _uiState.value.copy(
            isOnline = networkMonitor.checkOnlineNow(),
            hasPendingSync = pendingCount > 0,
            pendingChangesCount = pendingCount,
            turnstileImportPreview = _uiState.value.turnstileImportPreview,
            xlsxImportPreview = _uiState.value.xlsxImportPreview
        )
    }

    private fun applyNormalizedDay(month: MonthRecord, record: DayRecord): MonthRecord {
        val isEmpty = record.entrada.isNullOrBlank() &&
            record.almocoInicio.isNullOrBlank() &&
            record.almocoFim.isNullOrBlank() &&
            record.saida.isNullOrBlank() &&
            record.observacao.isBlank() &&
            record.type == DayType.NORMAL &&
            !record.ignoreAutoHoliday

        val updatedDays = if (isEmpty) {
            month.days.filterNot { it.day == record.day }
        } else {
            month.days.filterNot { it.day == record.day } + record
        }
        return month.copy(days = updatedDays.sortedBy { it.day })
    }

    fun suggestedFileName(): String {
        return "Planilha de Horas %02d.xlsx".format(_uiState.value.selectedMonth.monthValue)
    }

    fun loadTurnstileCsv(uri: Uri, userCpf: String) {
        loadSpreadsheetFile(uri, userCpf)
    }

    fun loadSpreadsheetFile(uri: Uri, userCpf: String) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            val colIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (colIdx >= 0 && cursor.moveToFirst()) cursor.getString(colIdx) else null
                        }
                        ?.takeIf { it.isNotBlank() }
                        ?: "planilha_ponto"

                    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Não foi possível abrir o arquivo selecionado.")

                    if (XlsxImporter.isZipBytes(bytes) || displayName.endsWith(".xlsx", ignoreCase = true)) {
                        XlsxImporter.parse(
                            bytes = bytes,
                            fileName = displayName,
                            fallbackYearMonth = _uiState.value.selectedMonth
                        )
                    } else {
                        TurnstileCsvImporter.parse(
                            bytes = bytes,
                            fileName = displayName,
                            preferredCpf = userCpf
                        )
                    }
                }
            }
            result.onSuccess { preview ->
                when (preview) {
                    is XlsxImportPreview -> _uiState.value = _uiState.value.copy(xlsxImportPreview = preview)
                    is TurnstileImportPreview -> _uiState.value = _uiState.value.copy(turnstileImportPreview = preview)
                }
            }.onFailure { err ->
                _messages.emit(
                    "Não foi possível ler a planilha: ${err.localizedMessage ?: "formato inválido"}"
                )
            }
        }
    }

    fun dismissXlsxImport() {
        _uiState.value = _uiState.value.copy(xlsxImportPreview = null)
    }

    fun confirmXlsxImport(overwriteExisting: Boolean) {
        val preview = _uiState.value.xlsxImportPreview ?: return
        _uiState.value = _uiState.value.copy(xlsxImportPreview = null)

        viewModelScope.launch {
            val state = _uiState.value
            val updatedMonths = mutableMapOf<YearMonth, MonthRecord>()
            var importedCount = 0

            for (impMonth in preview.months) {
                if (impMonth.days.isEmpty()) continue
                val ym = YearMonth.of(impMonth.year, impMonth.month)
                val baseMonth = if (ym == state.selectedMonth) {
                    state.month
                } else {
                    repository.load(currentUserId, ym)
                }
                var workingMonth = baseMonth
                var monthChanged = false

                for (impDay in impMonth.days) {
                    val existing = workingMonth.days.find { it.day == impDay.day }
                    val hasExisting = existing != null && (
                        !existing.entrada.isNullOrBlank() ||
                            !existing.saida.isNullOrBlank() ||
                            existing.type != DayType.NORMAL
                        )
                    if (!overwriteExisting && hasExisting) continue

                    workingMonth = applyNormalizedDay(
                        workingMonth,
                        DayRecord(
                            day = impDay.day,
                            entrada = impDay.entrada,
                            almocoInicio = impDay.almocoInicio,
                            almocoFim = impDay.almocoFim,
                            saida = impDay.saida,
                            observacao = impDay.observacao,
                            type = impDay.type,
                            ignoreAutoHoliday = existing?.ignoreAutoHoliday ?: false
                        )
                    )
                    importedCount++
                    monthChanged = true
                }

                if (monthChanged) {
                    saveAndTrySyncMonth(workingMonth)
                    updatedMonths[ym] = workingMonth
                }
            }

            if (updatedMonths.isEmpty()) {
                _messages.emit("Nenhum dia novo para importar (todos os dias já estavam preenchidos).")
                return@launch
            }

            val targetSelectedMonth = if (state.selectedMonth in updatedMonths) {
                state.selectedMonth
            } else {
                updatedMonths.keys.max()
            }
            val targetMonth = updatedMonths[targetSelectedMonth] ?: repository.load(currentUserId, targetSelectedMonth)
            refreshSummaries(selectedMonth = targetSelectedMonth, month = targetMonth)
            _messages.emit(
                "Planilha importada: $importedCount dia(s) em ${updatedMonths.size} mês(es)!"
            )
        }
    }

    fun dismissTurnstileImport() {
        _uiState.value = _uiState.value.copy(
            turnstileImportPreview = null,
            xlsxImportPreview = null,
            remindersEnabled = PontoReminderScheduler.isEnabled(getApplication())
        )
    }

    fun confirmTurnstileImport(includeDefaultLunch: Boolean, overwriteExisting: Boolean) {
        val preview = _uiState.value.turnstileImportPreview ?: return
        _uiState.value = _uiState.value.copy(
            turnstileImportPreview = null,
            xlsxImportPreview = null,
            remindersEnabled = PontoReminderScheduler.isEnabled(getApplication())
        )

        viewModelScope.launch {
            val state = _uiState.value
            val defaults = state.defaults
            val defAlmIni = TimeUtils.parse(defaults.almocoInicio)
            val defAlmFim = TimeUtils.parse(defaults.almocoFim)

            val groupedByMonth = preview.days.groupBy { YearMonth.from(it.date) }
            val updatedMonths = mutableMapOf<YearMonth, MonthRecord>()
            var importedCount = 0
            var cappedCount = 0

            for ((ym, importedDays) in groupedByMonth) {
                val baseMonth = if (ym == state.selectedMonth) {
                    state.month
                } else {
                    repository.load(currentUserId, ym)
                }
                val byDay = baseMonth.days.associateBy { it.day }.toMutableMap()
                var monthChanged = false

                for (item in importedDays) {
                    val dayNum = item.date.dayOfMonth
                    val existing = byDay[dayNum]
                    val hasExistingTimes = existing != null && (
                        !existing.entrada.isNullOrBlank() ||
                            !existing.almocoInicio.isNullOrBlank() ||
                            !existing.almocoFim.isNullOrBlank() ||
                            !existing.saida.isNullOrBlank()
                        )
                    if (!overwriteExisting && hasExistingTimes) continue

                    val entTime = TimeUtils.parse(item.firstEntry)
                    val saiTime = TimeUtils.parse(item.lastExit)
                    val applyLunch = includeDefaultLunch &&
                        entTime != null &&
                        saiTime != null &&
                        defAlmIni != null &&
                        defAlmFim != null &&
                        entTime.isBefore(defAlmIni) &&
                        saiTime.isAfter(defAlmFim)

                    val updatedRecord = DayRecord(
                        day = dayNum,
                        entrada = item.firstEntry,
                        almocoInicio = if (applyLunch) defaults.almocoInicio else null,
                        almocoFim = if (applyLunch) defaults.almocoFim else null,
                        saida = item.lastExit,
                        observacao = existing?.observacao.orEmpty(),
                        type = existing?.type ?: DayType.NORMAL,
                        ignoreAutoHoliday = existing?.ignoreAutoHoliday ?: false
                    )
                    byDay[dayNum] = updatedRecord
                    importedCount++
                    monthChanged = true
                    if (TimeUtils.exceedsDailyLimit(updatedRecord)) {
                        cappedCount++
                    }
                }

                if (monthChanged) {
                    val newMonth = baseMonth.copy(days = byDay.values.sortedBy { it.day })
                    saveAndTrySyncMonth(newMonth)
                    updatedMonths[ym] = newMonth
                }
            }

            if (updatedMonths.isEmpty()) {
                _messages.emit("Nenhum dia novo para importar (todos os dias já estavam preenchidos).")
                return@launch
            }

            val targetSelectedMonth = if (state.selectedMonth in updatedMonths) {
                state.selectedMonth
            } else {
                updatedMonths.keys.max()
            }
            val targetMonth = updatedMonths[targetSelectedMonth] ?: repository.load(currentUserId, targetSelectedMonth)
            refreshSummaries(selectedMonth = targetSelectedMonth, month = targetMonth)

            val capNotice = if (cappedCount > 0) {
                " ($cappedCount dia(s) com limite de 10:00 aplicado)."
            } else {
                ""
            }
            _messages.emit(
                "$importedCount dia(s) importado(s) em ${updatedMonths.size} mês(es)!$capNotice"
            )
        }
    }

    /**
     * Exporta a planilha do mês selecionado diretamente para uma URI escolhida pelo usuário via SAF,
     * garantindo truncamento completo antes da gravação binária.
     */
    fun exportTo(uri: Uri, employeeName: String = "", employeeCpf: String = "") {
        viewModelScope.launch {
            val result = runCatching {
                val month = _uiState.value.month
                withContext(Dispatchers.IO) {
                    val bytes = buildExportBytes(month, employeeName, employeeCpf)
                    val resolver = getApplication<Application>().contentResolver
                    val wroteViaFd = runCatching {
                        val pfd = resolver.openFileDescriptor(uri, "wt")
                            ?: resolver.openFileDescriptor(uri, "w")
                            ?: return@runCatching false
                        pfd.use { descriptor ->
                            FileOutputStream(descriptor.fileDescriptor).use { fos ->
                                runCatching { fos.channel.truncate(0L) }
                                fos.write(bytes)
                                fos.flush()
                                runCatching { fos.fd.sync() }
                            }
                        }
                        true
                    }.getOrDefault(false)

                    if (!wroteViaFd) {
                        val stream = runCatching { resolver.openOutputStream(uri, "rwt") }.getOrNull()
                            ?: runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                            ?: resolver.openOutputStream(uri)
                            ?: error("Não foi possível abrir o arquivo de destino.")
                        stream.use { out ->
                            out.write(bytes)
                            out.flush()
                        }
                    }
                }
            }
            if (result.isSuccess) {
                _messages.emit("Planilha salva com sucesso!")
            } else {
                _messages.emit("Erro ao salvar: ${result.exceptionOrNull()?.localizedMessage ?: "desconhecido"}")
            }
        }
    }

    /**
     * Salva a planilha diretamente na pasta Downloads do Android (sem depender de seletor de pasta).
     */
    fun exportToDownloads(employeeName: String = "", employeeCpf: String = "") {
        viewModelScope.launch {
            val fileName = suggestedFileName()
            val result = runCatching {
                val month = _uiState.value.month
                withContext(Dispatchers.IO) {
                    val context = getApplication<Application>()
                    val bytes = buildExportBytes(month, employeeName, employeeCpf)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val resolver = context.contentResolver
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(
                                MediaStore.Downloads.MIME_TYPE,
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            )
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: error("Não foi possível criar o arquivo em Downloads.")
                        try {
                            val out = resolver.openOutputStream(uri, "w")
                                ?: error("Não foi possível gravar o arquivo em Downloads.")
                            out.use { stream ->
                                stream.write(bytes)
                                stream.flush()
                            }
                            val publishValues = ContentValues().apply {
                                put(MediaStore.Downloads.IS_PENDING, 0)
                            }
                            resolver.update(uri, publishValues, null, null)
                        } catch (e: Throwable) {
                            runCatching { resolver.delete(uri, null, null) }
                            throw e
                        }
                        "Downloads/$fileName"
                    } else {
                        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                            ?: context.filesDir
                        dir.mkdirs()
                        val outFile = File(dir, fileName)
                        outFile.writeBytes(bytes)
                        outFile.absolutePath
                    }
                }
            }
            result.onSuccess { savedLocation ->
                _messages.emit("Planilha salva em $savedLocation")
            }.onFailure { err ->
                _messages.emit("Erro ao salvar em Downloads: ${err.localizedMessage ?: "desconhecido"}")
            }
        }
    }

    /**
     * Gera a planilha em cache interno e retorna uma URI segura via FileProvider para compartilhamento.
     */
    suspend fun exportForShare(employeeName: String = "", employeeCpf: String = ""): Uri {
        val context = getApplication<Application>()
        val month = _uiState.value.month
        val fileName = suggestedFileName()
        return withContext(Dispatchers.IO) {
            val bytes = buildExportBytes(month, employeeName, employeeCpf)
            val exportDir = File(context.cacheDir, "export").apply { mkdirs() }
            val outFile = File(exportDir, fileName)
            outFile.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
    }

    private fun buildExportBytes(
        month: MonthRecord,
        employeeName: String = "",
        employeeCpf: String = ""
    ): ByteArray {
        val context = getApplication<Application>()
        val vacations = _uiState.value.vacations.periods
        return ByteArrayOutputStream().use { baos ->
            context.assets.open("planilha_template.xlsx").use { template ->
                XlsxExporter.export(
                    template = template,
                    output = baos,
                    month = month,
                    vacations = vacations,
                    employeeName = employeeName,
                    employeeCpf = employeeCpf
                )
            }
            baos.toByteArray()
        }
    }

    private suspend fun refreshSummaries(
        selectedMonth: YearMonth = _uiState.value.selectedMonth,
        month: MonthRecord = _uiState.value.month,
        defaults: DefaultTimes = _uiState.value.defaults,
        vacations: VacationConfig = _uiState.value.vacations,
        today: LocalDate = _uiState.value.today
    ) {
        val overtimeYear = _uiState.value.selectedOvertimeYear
        val yearMonths = repository.loadYear(currentUserId, overtimeYear)
        val cycleLookup = loadCycleMonthsLookup(
            currentUserId,
            setOf(today.year - 1, today.year, today.year + 1, overtimeYear, overtimeYear + 1)
        )
        val pending = repository.loadPendingQueue(currentUserId)
        val pendingCount = visiblePendingCount(pending, inFlightGenerations.keys)
        _uiState.value = _uiState.value.copy(
            selectedMonth = selectedMonth,
            month = month,
            defaults = defaults,
            vacations = vacations,
            today = today,
            monthSummary = TimeUtils.computeMonthSummary(month, defaults, vacations.periods),
            yearMonths = yearMonths,
            yearSummary = TimeUtils.computeYearSummary(overtimeYear, yearMonths, defaults, vacations.periods),
            currentOvertimeCycle = TimeUtils.computeOvertimeCycleSummary(
                TimeUtils.overtimeCycleForDate(today),
                cycleLookup,
                defaults,
                vacations.periods,
                today
            ),
            yearOvertimeCycles = TimeUtils.overtimeCyclesForYear(overtimeYear).map {
                TimeUtils.computeOvertimeCycleSummary(it, cycleLookup, defaults, vacations.periods, today)
            },
            isOnline = networkMonitor.checkOnlineNow(),
            hasPendingSync = pendingCount > 0,
            pendingChangesCount = pendingCount,
            turnstileImportPreview = _uiState.value.turnstileImportPreview,
            xlsxImportPreview = _uiState.value.xlsxImportPreview,
            remindersEnabled = PontoReminderScheduler.isEnabled(getApplication())
        )
    }

    private fun upsertDay(month: MonthRecord, record: DayRecord): MonthRecord {
        val updated = month.days.filterNot { it.day == record.day } + record
        return month.copy(days = updated.sortedBy { it.day })
    }

    companion object {
        internal fun visiblePendingCount(queue: PendingSyncQueue, inFlightKeys: Set<String>): Int {
            val monthsCount = queue.pendingMonths.count { monthKey -> "month:$monthKey" !in inFlightKeys }
            val vacationsCount = if (queue.pendingVacations && "vacations" !in inFlightKeys) 1 else 0
            val defaultsCount = if (queue.pendingDefaults && "defaults" !in inFlightKeys) 1 else 0
            return monthsCount + vacationsCount + defaultsCount
        }
    }
}
