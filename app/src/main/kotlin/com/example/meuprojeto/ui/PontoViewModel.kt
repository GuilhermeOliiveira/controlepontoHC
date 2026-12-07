package com.example.meuprojeto.ui

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import com.example.meuprojeto.data.PontoRepository
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.data.VacationConfig
import com.example.meuprojeto.data.VacationPeriod
import com.example.meuprojeto.data.XlsxExporter
import com.example.meuprojeto.data.YearOvertimeSummary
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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Estado consolidado das abas Ponto, Horas Extras, Férias e configurações de jornada.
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
    val yearSummary: YearOvertimeSummary = TimeUtils.computeYearSummary(selectedOvertimeYear, emptyMap(), defaults, vacations.periods),
    val isSyncing: Boolean = false
)

/**
 * ViewModel principal que coordena registros diários, limite de 10h, feriados BR/SP,
 * banco de horas mensal/anual, controle de férias, sincronização Supabase e exportação `.xlsx`.
 */
class PontoViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PontoRepository(application)

    private val _uiState = MutableStateFlow(PontoUiState())
    val uiState: StateFlow<PontoUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var currentUserId: String = ""

    fun bindUser(userId: String) {
        if (userId == currentUserId && _uiState.value.userId == userId) return
        currentUserId = userId
        viewModelScope.launch {
            reloadAll(syncCloud = userId.isNotBlank())
        }
    }

    private suspend fun reloadAll(syncCloud: Boolean) {
        val today = LocalDate.now()
        val ym = _uiState.value.selectedMonth
        val overtimeYear = _uiState.value.selectedOvertimeYear

        if (syncCloud) {
            _uiState.value = _uiState.value.copy(isSyncing = true)
            repository.pullFromCloud(currentUserId, overtimeYear)
            if (ym.year != overtimeYear) {
                repository.pullFromCloud(currentUserId, ym.year)
            }
        }

        val defaults = repository.loadDefaults(currentUserId)
        val vacations = repository.loadVacations(currentUserId)
        val month = repository.load(currentUserId, ym)
        val yearMonths = repository.loadYear(currentUserId, overtimeYear)

        _uiState.value = PontoUiState(
            userId = currentUserId,
            selectedMonth = ym,
            month = month,
            defaults = defaults,
            vacations = vacations,
            today = today,
            monthSummary = TimeUtils.computeMonthSummary(month, defaults, vacations.periods),
            selectedOvertimeYear = overtimeYear,
            yearSummary = TimeUtils.computeYearSummary(overtimeYear, yearMonths, defaults, vacations.periods),
            isSyncing = false
        )
    }

    fun syncNow() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncing = true)
            val status = repository.pullFromCloud(
                userId = currentUserId,
                year = _uiState.value.selectedOvertimeYear,
                forceRetry = true
            )
            reloadAll(syncCloud = false)
            _messages.emit(
                when (status) {
                    CloudSyncStatus.SUCCESS -> "Dados sincronizados com o Supabase."
                    CloudSyncStatus.TABLES_NOT_CREATED ->
                        "Tabelas não criadas no Supabase (404). Execute supabase_schema.sql no SQL Editor."
                    CloudSyncStatus.FAILED ->
                        "Sem conexão com o Supabase. Seus dados continuam salvos localmente."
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

    private fun switchMonth(ym: YearMonth) {
        viewModelScope.launch {
            val loaded = repository.load(currentUserId, ym)
            val state = _uiState.value
            _uiState.value = state.copy(
                selectedMonth = ym,
                month = loaded,
                today = LocalDate.now(),
                monthSummary = TimeUtils.computeMonthSummary(loaded, state.defaults, state.vacations.periods)
            )
        }
    }

    fun selectOvertimeYear(year: Int) {
        viewModelScope.launch {
            val state = _uiState.value
            val yearMonths = repository.loadYear(currentUserId, year)
            _uiState.value = state.copy(
                selectedOvertimeYear = year,
                yearSummary = TimeUtils.computeYearSummary(year, yearMonths, state.defaults, state.vacations.periods)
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
            repository.save(currentUserId, newMonth)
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

            val isEmpty = record.entrada.isNullOrBlank() &&
                record.almocoInicio.isNullOrBlank() &&
                record.almocoFim.isNullOrBlank() &&
                record.saida.isNullOrBlank() &&
                record.observacao.isBlank() &&
                record.type == DayType.NORMAL

            val current = _uiState.value.month
            val updatedDays = if (isEmpty) {
                current.days.filterNot { it.day == record.day }
            } else {
                current.days.filterNot { it.day == record.day } + record
            }
            val newMonth = current.copy(days = updatedDays.sortedBy { it.day })
            repository.save(currentUserId, newMonth)
            refreshSummaries(month = newMonth)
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
                if (autoHolidays.containsKey(day)) continue
                if (state.vacations.periods.any { it.contains(date) }) continue

                val existing = byDay[day]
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
                        type = DayType.NORMAL
                    )
                    count++
                }
            }

            val newMonth = state.month.copy(days = byDay.values.sortedBy { it.day })
            repository.save(currentUserId, newMonth)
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
            repository.saveDefaults(currentUserId, defaults)
            refreshSummaries(defaults = defaults)
            _messages.emit("Horários padrão salvos.")
        }
    }

    fun addOrUpdateVacation(period: VacationPeriod) {
        viewModelScope.launch {
            val state = _uiState.value
            val updatedPeriods = (state.vacations.periods.filterNot { it.id == period.id } + period)
                .sortedBy { it.startDate }
            val updatedConfig = state.vacations.copy(periods = updatedPeriods)
            repository.saveVacations(currentUserId, updatedConfig)
            refreshSummaries(vacations = updatedConfig)
            _messages.emit("Período de férias salvo.")
        }
    }

    fun deleteVacation(periodId: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val updatedConfig = state.vacations.copy(
                periods = state.vacations.periods.filterNot { it.id == periodId }
            )
            repository.saveVacations(currentUserId, updatedConfig)
            refreshSummaries(vacations = updatedConfig)
            _messages.emit("Período de férias removido.")
        }
    }

    fun updateAnnualVacationAllowance(days: Int) {
        viewModelScope.launch {
            val clamped = days.coerceIn(1, 60)
            val updatedConfig = _uiState.value.vacations.copy(annualAllowanceDays = clamped)
            repository.saveVacations(currentUserId, updatedConfig)
            refreshSummaries(vacations = updatedConfig)
            _messages.emit("Saldo anual de férias atualizado para $clamped dias.")
        }
    }

    fun suggestedFileName(): String {
        return "Planilha de Horas %02d.xlsx".format(_uiState.value.selectedMonth.monthValue)
    }

    /**
     * Exporta a planilha do mês selecionado diretamente para uma URI escolhida pelo usuário via SAF.
     */
    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val result = runCatching {
                val month = _uiState.value.month
                withContext(Dispatchers.IO) {
                    val bytes = buildExportBytes(month)
                    val resolver = getApplication<Application>().contentResolver
                    val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                        ?: resolver.openOutputStream(uri)
                        ?: error("Não foi possível abrir o arquivo de destino.")
                    stream.use { out ->
                        out.write(bytes)
                        out.flush()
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
    fun exportToDownloads() {
        viewModelScope.launch {
            val fileName = suggestedFileName()
            val result = runCatching {
                val month = _uiState.value.month
                withContext(Dispatchers.IO) {
                    val context = getApplication<Application>()
                    val bytes = buildExportBytes(month)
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
                            resolver.openOutputStream(uri)?.use { out ->
                                out.write(bytes)
                                out.flush()
                            } ?: error("Não foi possível gravar o arquivo em Downloads.")
                            values.clear()
                            values.put(MediaStore.Downloads.IS_PENDING, 0)
                            resolver.update(uri, values, null, null)
                        } catch (e: Throwable) {
                            resolver.delete(uri, null, null)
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
    suspend fun exportForShare(): Uri {
        val context = getApplication<Application>()
        val month = _uiState.value.month
        val fileName = suggestedFileName()
        return withContext(Dispatchers.IO) {
            val bytes = buildExportBytes(month)
            val exportDir = File(context.cacheDir, "export").apply { mkdirs() }
            val outFile = File(exportDir, fileName)
            outFile.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
    }

    private fun buildExportBytes(month: MonthRecord): ByteArray {
        val context = getApplication<Application>()
        val vacations = _uiState.value.vacations.periods
        return ByteArrayOutputStream().use { baos ->
            context.assets.open("planilha_template.xlsx").use { template ->
                XlsxExporter.export(template, baos, month, vacations)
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
        _uiState.value = _uiState.value.copy(
            selectedMonth = selectedMonth,
            month = month,
            defaults = defaults,
            vacations = vacations,
            today = today,
            monthSummary = TimeUtils.computeMonthSummary(month, defaults, vacations.periods),
            yearSummary = TimeUtils.computeYearSummary(overtimeYear, yearMonths, defaults, vacations.periods)
        )
    }

    private fun upsertDay(month: MonthRecord, record: DayRecord): MonthRecord {
        val updated = month.days.filterNot { it.day == record.day } + record
        return month.copy(days = updated.sortedBy { it.day })
    }
}
