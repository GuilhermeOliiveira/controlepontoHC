import { useState } from 'react'
import { AlertTriangle, Calendar, Check, Clock, RotateCcw, Trash2, X } from 'lucide-react'
import type { Holiday } from '../lib/holidays'
import {
  ALL_DAY_TYPES,
  DayTypeLabels,
  type DayRecord,
  type DayType,
  type DefaultTimes
} from '../lib/models'
import {
  dayOfWeekUtc,
  effectiveDayType,
  exceedsDailyLimit,
  formatMinutesToHHmm,
  formatSignedMinutes,
  rawTotalDayMinutes,
  toIsoDate
} from '../lib/timeUtils'

interface DayEditorModalProps {
  year: number
  month: number
  initialRecord: DayRecord
  autoHoliday?: Holiday
  isVacationDay: boolean
  defaults: DefaultTimes
  onDismiss: () => void
  onSave: (record: DayRecord) => void
  onMoveHoliday: (fromDate: string, toDate: string, holidayName: string) => void
}

const WEEKDAY_PT = ['Domingo', 'Segunda-feira', 'Terça-feira', 'Quarta-feira', 'Quinta-feira', 'Sexta-feira', 'Sábado']
const MONTH_PT = [
  'janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho',
  'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro'
]

export function DayEditorModal({
  year,
  month,
  initialRecord,
  autoHoliday,
  isVacationDay,
  defaults,
  onDismiss,
  onSave,
  onMoveHoliday
}: DayEditorModalProps) {
  const isoDate = toIsoDate(year, month, initialRecord.day)
  const dow = dayOfWeekUtc(year, month, initialRecord.day)
  const isWeekend = dow === 0 || dow === 6

  const [entrada, setEntrada] = useState(initialRecord.entrada ?? '')
  const [almocoInicio, setAlmocoInicio] = useState(initialRecord.almocoInicio ?? '')
  const [almocoFim, setAlmocoFim] = useState(initialRecord.almocoFim ?? '')
  const [saida, setSaida] = useState(initialRecord.saida ?? '')
  const [observacao, setObservacao] = useState(initialRecord.observacao ?? '')
  const [ignoreAutoHoliday, setIgnoreAutoHoliday] = useState(Boolean(initialRecord.ignoreAutoHoliday))
  const [dayType, setDayType] = useState<DayType>(() =>
    effectiveDayType(initialRecord, autoHoliday, isVacationDay)
  )
  const [moveDateTarget, setMoveDateTarget] = useState<string | null>(null)

  const draft: DayRecord = {
    day: initialRecord.day,
    entrada: entrada || null,
    almocoInicio: almocoInicio || null,
    almocoFim: almocoFim || null,
    saida: saida || null,
    observacao,
    type: dayType,
    ignoreAutoHoliday
  }

  const rawMin = rawTotalDayMinutes(draft)
  const exceedsTen = exceedsDailyLimit(draft)
  const isNegative = rawMin != null && rawMin < 0
  const dailyTarget = rawTotalDayMinutes(defaults) ?? 8 * 60
  const requirement = isWeekend || dayType !== 'NORMAL' ? 0 : dailyTarget
  const liveDelta = rawMin != null && !isNegative && !exceedsTen ? rawMin - requirement : null

  function handleSelectDayType(type: DayType) {
    setDayType(type)
    if (type === 'NORMAL' && autoHoliday) {
      setIgnoreAutoHoliday(true)
      const trimObs = observacao.trim().toLowerCase()
      if (trimObs === autoHoliday.name.toLowerCase() || trimObs === 'feriado') {
        setObservacao('')
      }
    } else if (type === 'FERIADO') {
      setIgnoreAutoHoliday(false)
      if (!observacao.trim()) setObservacao(autoHoliday?.name || 'Feriado')
    } else if (type === 'ATESTADO' && !observacao.trim()) {
      setObservacao('Atestado')
    } else if (type === 'FOLGA' && !observacao.trim()) {
      setObservacao('Folga')
    } else if (type === 'FERIAS' && !observacao.trim()) {
      setObservacao('Férias')
    }
  }

  function handleClearDay() {
    setEntrada('')
    setAlmocoInicio('')
    setAlmocoFim('')
    setSaida('')
    setObservacao('')
    setDayType('NORMAL')
    if (autoHoliday) setIgnoreAutoHoliday(true)
  }

  function handleApplyDefaults() {
    setEntrada(defaults.entrada)
    setAlmocoInicio(defaults.almocoInicio)
    setAlmocoFim(defaults.almocoFim)
    setSaida(defaults.saida)
    setDayType('NORMAL')
    if (autoHoliday) setIgnoreAutoHoliday(true)
  }

  return (
    <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
      <div className="bg-white rounded-2xl max-w-lg w-full max-h-[92vh] overflow-y-auto border border-[#E2E8F0] shadow-xl p-6 space-y-5">
        {/* Header */}
        <div className="flex items-start justify-between gap-3">
          <div>
            <p className="text-xs font-semibold text-[#2563EB]">
              {autoHoliday && !ignoreAutoHoliday
                ? `Feriado · ${autoHoliday.name}`
                : autoHoliday && ignoreAutoHoliday
                  ? `Feriado automático removido · ${autoHoliday.name}`
                  : 'Editar registro'}
            </p>
            <h3 className="text-lg font-bold text-[#1E293B]">
              {WEEKDAY_PT[dow]}, {String(initialRecord.day).padStart(2, '0')} de {MONTH_PT[month - 1]}
            </h3>
          </div>

          <div className="flex items-center gap-2">
            {rawMin != null && !isNegative && (
              <div className="text-right">
                <span
                  className={`inline-block px-2.5 py-1 rounded-full text-xs font-bold tabular-nums ${
                    exceedsTen
                      ? 'bg-red-100 text-red-800'
                      : 'bg-emerald-100 text-emerald-800'
                  }`}
                >
                  {formatMinutesToHHmm(rawMin)}
                </span>
                {liveDelta != null && liveDelta !== 0 && (
                  <p
                    className={`text-[11px] font-bold tabular-nums mt-0.5 ${
                      liveDelta < 0 ? 'text-[#DC2626]' : 'text-emerald-700'
                    }`}
                  >
                    Banco {formatSignedMinutes(liveDelta)}
                  </p>
                )}
              </div>
            )}
            <button
              type="button"
              onClick={onDismiss}
              aria-label="Fechar editor"
              className="w-9 h-9 rounded-lg flex items-center justify-center text-[#475569] hover:bg-slate-100"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Classification chips */}
        <div className="space-y-2">
          <p className="text-xs font-semibold text-[#475569]">Classificação do dia</p>
          <div className="flex flex-wrap gap-2">
            {ALL_DAY_TYPES.map((type) => {
              const selected = dayType === type
              return (
                <button
                  key={type}
                  type="button"
                  onClick={() => handleSelectDayType(type)}
                  className={`px-3 py-1.5 rounded-full text-xs font-semibold border transition-colors flex items-center gap-1.5 ${
                    selected
                      ? 'bg-[#2563EB] text-white border-[#2563EB]'
                      : 'bg-white text-[#475569] border-[#E2E8F0] hover:bg-slate-50'
                  }`}
                >
                  {selected && <Check className="w-3.5 h-3.5" />}
                  {DayTypeLabels[type]}
                </button>
              )
            })}
          </div>
          {dayType !== 'NORMAL' && (
            <p className="text-xs text-[#2563EB]">
              Este dia é descontado da meta mensal de horas (não gera saldo negativo).
            </p>
          )}
        </div>

        {/* Auto-holiday override / move card */}
        {(autoHoliday || dayType === 'FERIADO') && (
          <div className="p-3.5 rounded-xl bg-[#E9EFF8]/65 border border-[#E2E8F0] space-y-2.5">
            {autoHoliday && !ignoreAutoHoliday && dayType === 'FERIADO' && (
              <>
                <p className="text-xs font-bold text-[#1E293B]">
                  Feriado automático: {autoHoliday.name}
                </p>
                <p className="text-xs text-[#475569]">
                  Se a data estiver incorreta ou você trabalhou normalmente:
                </p>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => handleSelectDayType('NORMAL')}
                    className="px-3 py-1.5 rounded-lg border border-[#E2E8F0] bg-white text-xs font-semibold text-[#1E293B] hover:bg-slate-50"
                  >
                    Remover feriado
                  </button>
                  <button
                    type="button"
                    onClick={() => setMoveDateTarget(isoDate)}
                    className="px-3 py-1.5 rounded-lg border border-[#2563EB]/40 bg-white text-xs font-semibold text-[#2563EB] hover:bg-blue-50 flex items-center gap-1.5"
                  >
                    <Calendar className="w-3.5 h-3.5" />
                    Mudar data
                  </button>
                </div>
              </>
            )}

            {autoHoliday && ignoreAutoHoliday && (
              <div className="flex items-center justify-between gap-2 flex-wrap">
                <p className="text-xs text-[#475569]">
                  Feriado automático removido ({autoHoliday.name})
                </p>
                <button
                  type="button"
                  onClick={() => {
                    setIgnoreAutoHoliday(false)
                    setDayType('FERIADO')
                    if (!observacao.trim()) setObservacao(autoHoliday.name)
                  }}
                  className="px-3 py-1.5 rounded-lg border border-[#2563EB]/40 bg-white text-xs font-semibold text-[#2563EB] hover:bg-blue-50 flex items-center gap-1.5"
                >
                  <RotateCcw className="w-3.5 h-3.5" />
                  Restaurar feriado
                </button>
              </div>
            )}

            {!autoHoliday && dayType === 'FERIADO' && (
              <div className="flex items-center justify-between gap-2 flex-wrap">
                <p className="text-xs font-bold text-[#1E293B]">Dia marcado como feriado</p>
                <button
                  type="button"
                  onClick={() => setMoveDateTarget(isoDate)}
                  className="px-3 py-1.5 rounded-lg border border-[#2563EB]/40 bg-white text-xs font-semibold text-[#2563EB] hover:bg-blue-50 flex items-center gap-1.5"
                >
                  <Calendar className="w-3.5 h-3.5" />
                  Mudar data do feriado
                </button>
              </div>
            )}

            {moveDateTarget !== null && (
              <div className="pt-2 border-t border-[#E2E8F0] flex flex-wrap items-center gap-2">
                <input
                  type="date"
                  value={moveDateTarget}
                  onChange={(e) => setMoveDateTarget(e.target.value)}
                  className="h-9 px-2.5 rounded-lg border border-[#E2E8F0] bg-white text-xs tabular-nums"
                />
                <button
                  type="button"
                  disabled={!moveDateTarget || moveDateTarget === isoDate}
                  onClick={() => {
                    if (!moveDateTarget) return
                    const name = observacao.trim() || autoHoliday?.name || 'Feriado'
                    onMoveHoliday(isoDate, moveDateTarget, name)
                    setMoveDateTarget(null)
                    onDismiss()
                  }}
                  className="px-3 h-9 rounded-lg bg-[#2563EB] text-white text-xs font-semibold disabled:opacity-50"
                >
                  Confirmar mudança
                </button>
                <button
                  type="button"
                  onClick={() => setMoveDateTarget(null)}
                  className="px-2.5 h-9 rounded-lg text-xs text-[#475569] hover:bg-slate-200/60"
                >
                  Cancelar
                </button>
              </div>
            )}
          </div>
        )}

        {/* 10h validation banner */}
        {(exceedsTen || isNegative) && (
          <div className="flex items-start gap-2.5 p-3 rounded-xl bg-red-50 border border-red-200 text-red-800 text-xs">
            <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5 text-[#DC2626]" />
            <span>
              {exceedsTen
                ? `Máximo permitido é de 10:00 diárias (atual: ${formatMinutesToHHmm(rawMin!)}). Ajuste os horários para salvar.`
                : 'A saída não pode ser anterior à entrada.'}
            </span>
          </div>
        )}

        {/* 2x2 Time Inputs */}
        <div className="grid grid-cols-2 gap-3">
          {[
            { label: 'Entrada', value: entrada, setValue: setEntrada },
            { label: 'Início Almoço', value: almocoInicio, setValue: setAlmocoInicio },
            { label: 'Fim Almoço', value: almocoFim, setValue: setAlmocoFim },
            { label: 'Saída', value: saida, setValue: setSaida }
          ].map((f) => (
            <div
              key={f.label}
              className="p-3 rounded-xl border border-[#E2E8F0] bg-[#F8FAFC] space-y-1.5"
            >
              <div className="flex items-center justify-between">
                <span className="text-[11px] font-semibold text-[#475569]">{f.label}</span>
                {f.value && (
                  <button
                    type="button"
                    onClick={() => f.setValue('')}
                    className="text-[11px] text-[#475569] hover:text-[#DC2626]"
                  >
                    Limpar
                  </button>
                )}
              </div>
              <input
                type="time"
                value={f.value}
                onChange={(e) => f.setValue(e.target.value)}
                className="w-full h-10 px-2.5 rounded-lg border border-[#E2E8F0] bg-white text-sm font-bold tabular-nums focus:border-[#2563EB] focus:outline-none"
              />
            </div>
          ))}
        </div>

        {/* Observation + presets */}
        <div className="space-y-2">
          <label className="block text-xs font-semibold text-[#475569]">
            Atividade / Observação
          </label>
          <input
            type="text"
            value={observacao}
            onChange={(e) => setObservacao(e.target.value)}
            placeholder="Ex.: Atestado, Feriado ou atividade"
            className="w-full h-11 px-3.5 rounded-xl border border-[#E2E8F0] text-sm focus:border-[#2563EB] focus:outline-none"
          />
          <div className="flex flex-wrap gap-1.5">
            {['Atestado', 'Feriado', 'Folga', 'Home Office'].map((preset) => (
              <button
                key={preset}
                type="button"
                onClick={() => {
                  setObservacao(preset)
                  if (preset === 'Atestado') handleSelectDayType('ATESTADO')
                  else if (preset === 'Feriado') handleSelectDayType('FERIADO')
                  else if (preset === 'Folga') handleSelectDayType('FOLGA')
                }}
                className="px-2.5 py-1 rounded-full border border-[#E2E8F0] text-xs font-medium text-[#475569] hover:bg-slate-100"
              >
                {preset}
              </button>
            ))}
          </div>
        </div>

        {/* Actions */}
        <div className="grid grid-cols-2 gap-2.5">
          <button
            type="button"
            onClick={handleApplyDefaults}
            className="h-11 rounded-xl border border-[#E2E8F0] text-sm font-semibold text-[#1E293B] hover:bg-slate-50 flex items-center justify-center gap-1.5"
          >
            <Clock className="w-4 h-4 text-[#2563EB]" />
            Padrão
          </button>
          <button
            type="button"
            onClick={handleClearDay}
            className="h-11 rounded-xl border border-red-200 text-sm font-semibold text-[#DC2626] hover:bg-red-50 flex items-center justify-center gap-1.5"
          >
            <Trash2 className="w-4 h-4" />
            Limpar dia
          </button>
        </div>

        <button
          type="button"
          disabled={exceedsTen || isNegative}
          onClick={() =>
            onSave({
              day: initialRecord.day,
              entrada: entrada || null,
              almocoInicio: almocoInicio || null,
              almocoFim: almocoFim || null,
              saida: saida || null,
              observacao: observacao.trim(),
              type: dayType,
              ignoreAutoHoliday: autoHoliday && dayType === 'NORMAL' ? true : ignoreAutoHoliday
            })
          }
          className="w-full h-12 rounded-xl bg-[#2563EB] text-white font-bold text-sm hover:bg-blue-700 disabled:opacity-50 flex items-center justify-center gap-2"
        >
          <Check className="w-4 h-4" />
          Salvar alterações
        </button>
      </div>
    </div>
  )
}
