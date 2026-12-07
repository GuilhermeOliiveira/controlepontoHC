package com.example.meuprojeto.ui

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.meuprojeto.data.DayRecord
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.MonthRecord
import com.example.meuprojeto.data.PontoRepository
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.data.XlsxExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Estado imutável da tela principal de controle de ponto.
 */
data class PontoUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val month: MonthRecord = MonthRecord(selectedMonth.year, selectedMonth.monthValue),
    val defaults: DefaultTimes = DefaultTimes(),
    val today: LocalDate = LocalDate.now()
)

/**
 * ViewModel principal que coordena o estado da UI, marcações rápidas, edição de registros e exportação `.xlsx`.
 */
class PontoViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PontoRepository(application)

    private val _uiState = MutableStateFlow(PontoUiState())
    val uiState: StateFlow<PontoUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            val today = LocalDate.now()
            val ym = YearMonth.from(today)
            val month = repository.load(ym)
            val defaults = repository.loadDefaults()
            _uiState.value = PontoUiState(
                selectedMonth = ym,
                month = month,
                defaults = defaults,
                today = today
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
            val loaded = repository.load(ym)
            _uiState.value = _uiState.value.copy(
                selectedMonth = ym,
                month = loaded,
                today = LocalDate.now()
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
                repository.load(targetYm)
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
            repository.save(newMonth)
            _uiState.value = _uiState.value.copy(
                selectedMonth = targetYm,
                month = newMonth,
                today = nowDate
            )
            _messages.emit("$label registrada às $formattedTime")
        }
    }

    fun updateDay(record: DayRecord) {
        viewModelScope.launch {
            val isEmpty = record.entrada.isNullOrBlank() &&
                record.almocoInicio.isNullOrBlank() &&
                record.almocoFim.isNullOrBlank() &&
                record.saida.isNullOrBlank() &&
                record.observacao.isBlank()

            val current = _uiState.value.month
            val updatedDays = if (isEmpty) {
                current.days.filterNot { it.day == record.day }
            } else {
                current.days.filterNot { it.day == record.day } + record
            }
            val newMonth = current.copy(days = updatedDays.sortedBy { it.day })
            repository.save(newMonth)
            _uiState.value = _uiState.value.copy(month = newMonth)
        }
    }

    fun clearDay(day: Int) {
        viewModelScope.launch {
            val current = _uiState.value.month
            val newMonth = current.copy(days = current.days.filterNot { it.day == day })
            repository.save(newMonth)
            _uiState.value = _uiState.value.copy(month = newMonth)
        }
    }

    fun fillDefault(day: Int) {
        val current = _uiState.value.month
        val defaults = _uiState.value.defaults
        val existing = current.days.find { it.day == day } ?: DayRecord(day = day)
        updateDay(
            existing.copy(
                entrada = defaults.entrada,
                almocoInicio = defaults.almocoInicio,
                almocoFim = defaults.almocoFim,
                saida = defaults.saida
            )
        )
    }

    fun fillAllWeekdaysWithDefault() {
        viewModelScope.launch {
            val state = _uiState.value
            val ym = state.selectedMonth
            val defaults = state.defaults
            val byDay = state.month.days.associateBy { it.day }.toMutableMap()
            var count = 0

            for (day in 1..ym.lengthOfMonth()) {
                val dow = ym.atDay(day).dayOfWeek
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) continue

                val existing = byDay[day]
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
                        saida = defaults.saida
                    )
                    count++
                }
            }

            val newMonth = state.month.copy(days = byDay.values.sortedBy { it.day })
            repository.save(newMonth)
            _uiState.value = state.copy(month = newMonth)
            _messages.emit(
                if (count > 0) "$count dias úteis preenchidos com o padrão."
                else "Nenhum dia útil vazio para preencher."
            )
        }
    }

    fun saveDefaults(defaults: DefaultTimes) {
        viewModelScope.launch {
            repository.saveDefaults(defaults)
            _uiState.value = _uiState.value.copy(defaults = defaults)
            _messages.emit("Horários padrão salvos.")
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
                    val context = getApplication<Application>()
                    context.assets.open("planilha_template.xlsx").use { template ->
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            XlsxExporter.export(template, out, month)
                        } ?: error("Não foi possível abrir o arquivo de destino.")
                    }
                }
            }
            if (result.isSuccess) {
                _messages.emit("Planilha salva com sucesso!")
            } else {
                _messages.emit("Erro ao exportar: ${result.exceptionOrNull()?.localizedMessage ?: "desconhecido"}")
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
            val exportDir = File(context.cacheDir, "export").apply { mkdirs() }
            val outFile = File(exportDir, fileName)
            context.assets.open("planilha_template.xlsx").use { template ->
                outFile.outputStream().use { out ->
                    XlsxExporter.export(template, out, month)
                }
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
    }

    private fun upsertDay(month: MonthRecord, record: DayRecord): MonthRecord {
        val updated = month.days.filterNot { it.day == record.day } + record
        return month.copy(days = updated.sortedBy { it.day })
    }
}
