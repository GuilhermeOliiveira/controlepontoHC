import { useEffect, useMemo, useState } from 'react'
import {
  CalendarClock,
  ChevronLeft,
  ChevronRight,
  TrendingDown,
  TrendingUp
} from 'lucide-react'
import type { OvertimeCycleSummary, YearOvertimeSummary } from '../lib/models'
import { cycleTagForMonth, formatMinutesToHHmm, formatSignedMinutes } from '../lib/timeUtils'

type ExtrasViewMode = 'CURRENT_CYCLE' | 'HISTORY'
type HistoryMonthsFilter = 'CYCLE' | 'ALL'

const MONTH_NAMES_SHORT = [
  'Jan', 'Fev', 'Mar', 'Abr', 'Mai', 'Jun',
  'Jul', 'Ago', 'Set', 'Out', 'Nov', 'Dez'
]

const MONTH_NAMES_FULL = [
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro'
]

interface HorasExtrasPageProps {
  yearSummary: YearOvertimeSummary
  currentCycle: OvertimeCycleSummary
  yearCycles: OvertimeCycleSummary[]
  onSelectYear: (year: number) => void
  onOpenMonth: (year: number, month: number) => void
}

function fmtBrDate(iso: string): string {
  const [y, m, d] = iso.split('-')
  return `${d}/${m}/${y}`
}

function fmtShortBrDate(iso: string): string {
  const [, m, d] = iso.split('-')
  return `${d}/${m}`
}

function cycleStatusPill(summary: OvertimeCycleSummary): { label: string; className: string } {
  if (summary.status === 'CLOSED') {
    return {
      label: 'Encerrado · Pago',
      className: 'bg-slate-100 text-[#475569] border border-[#E2E8F0]'
    }
  }
  if (summary.status === 'UPCOMING') {
    return {
      label: 'Próximo',
      className: 'bg-blue-50 text-[#2563EB] border border-blue-200'
    }
  }
  if (summary.isClosingDay) {
    return {
      label: 'Fecha hoje',
      className: 'bg-amber-100 text-amber-900 border border-amber-300'
    }
  }
  if (summary.isResetDay) {
    return {
      label: 'Iniciado hoje',
      className: 'bg-emerald-100 text-emerald-800 border border-emerald-200'
    }
  }
  if (summary.isClosingSoon) {
    return {
      label: `Fecha em ${summary.daysRemaining}d`,
      className: 'bg-amber-50 text-amber-800 border border-amber-200'
    }
  }
  return {
    label: 'Em andamento',
    className: 'bg-emerald-50 text-emerald-800 border border-emerald-200'
  }
}

export function HorasExtrasPage({
  yearSummary,
  currentCycle,
  yearCycles,
  onSelectYear,
  onOpenMonth
}: HorasExtrasPageProps) {
  const [viewMode, setViewMode] = useState<ExtrasViewMode>('CURRENT_CYCLE')
  const [historyFilter, setHistoryFilter] = useState<HistoryMonthsFilter>('CYCLE')

  const defaultCycleId = useMemo(() => {
    const active = yearCycles.find((c) => c.status === 'ACTIVE')
    return active?.cycle.id ?? yearCycles[0]?.cycle.id ?? ''
  }, [yearCycles])

  const [selectedCycleId, setSelectedCycleId] = useState<string>(defaultCycleId)

  useEffect(() => {
    if (!yearCycles.some((c) => c.cycle.id === selectedCycleId)) {
      setSelectedCycleId(defaultCycleId)
    }
  }, [yearCycles, selectedCycleId, defaultCycleId])

  const selectedHistoryCycle =
    yearCycles.find((c) => c.cycle.id === selectedCycleId) ?? yearCycles[0]

  const highlightedCycleMonths = useMemo(() => {
    const set = new Set<number>()
    if (selectedHistoryCycle) {
      for (const m of selectedHistoryCycle.cycle.months) {
        if (m.year === yearSummary.year) set.add(m.month)
      }
    }
    return set
  }, [selectedHistoryCycle, yearSummary.year])

  const cycleBank = currentCycle.totalBankBalanceMinutes
  const cycleHelperText =
    cycleBank > 0
      ? 'Saldo positivo acumulado para compensar ou receber no fechamento.'
      : cycleBank < 0
        ? 'Saldo devedor a compensar antes do fechamento do ciclo.'
        : 'Banco de horas zerado neste ciclo até o momento.'

  const cycleStatusLabel = currentCycle.isClosingDay
    ? `Fecha hoje · ${currentCycle.cycle.label}`
    : currentCycle.isResetDay
      ? `Novo ciclo iniciado hoje · ${currentCycle.cycle.label}`
      : currentCycle.isClosingSoon
        ? `Fecha em ${currentCycle.daysRemaining} dia(s) · ${currentCycle.cycle.label}`
        : `Ciclo atual · ${currentCycle.cycle.label}`

  const maxAbsBank = Math.max(
    60,
    ...yearSummary.months.map((m) => Math.abs(m.overtimeBankDeltaMinutes))
  )

  return (
    <div className="space-y-5 pb-20 lg:pb-6">
      {/* Segmented Control (Progressive Disclosure: Current Cycle vs Annual History) */}
      <div
        role="tablist"
        aria-label="Visualização do banco de horas"
        className="grid grid-cols-2 gap-1.5 bg-[#E9EFF8] p-1.5 rounded-2xl border border-[#E2E8F0] max-w-md"
      >
        {(
          [
            { id: 'CURRENT_CYCLE', label: 'Ciclo atual' },
            { id: 'HISTORY', label: 'Histórico anual' }
          ] as { id: ExtrasViewMode; label: string }[]
        ).map((tab) => {
          const selected = viewMode === tab.id
          return (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={selected}
              onClick={() => setViewMode(tab.id)}
              className={`min-h-11 px-4 rounded-xl text-sm font-bold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] ${
                selected
                  ? 'bg-white text-[#2563EB] shadow-xs'
                  : 'text-[#475569] hover:text-[#1E293B]'
              }`}
            >
              {tab.label}
            </button>
          )
        })}
      </div>

      {viewMode === 'CURRENT_CYCLE' ? (
        <div className="space-y-5">
          {/* Minimalist Swiss Hero Card — Single Protagonist: Active 4-Month Cycle */}
          <section
            aria-label="Resumo do ciclo atual do banco de horas"
            className="hero-gradient text-white rounded-3xl p-6 sm:p-7 shadow-md border border-white/20 space-y-6"
          >
            <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-4">
              <div className="space-y-2">
                <span className="inline-flex items-center gap-2 px-3 py-1 rounded-full glass-panel text-xs font-semibold">
                  <span
                    aria-hidden="true"
                    className={`w-2 h-2 rounded-full ${
                      currentCycle.isClosingSoon || currentCycle.isClosingDay
                        ? 'bg-amber-300'
                        : 'bg-emerald-400'
                    }`}
                  />
                  <span>{cycleStatusLabel}</span>
                </span>
                <div>
                  <p className="text-xs text-blue-100/80 font-medium">
                    Saldo do banco neste ciclo (4 meses)
                  </p>
                  <p className="text-4xl sm:text-5xl font-extrabold tabular-nums tracking-tight mt-1">
                    {formatSignedMinutes(cycleBank)}
                  </p>
                </div>
                <p className="text-xs text-blue-100/90 max-w-md leading-relaxed">
                  {cycleHelperText}
                </p>
              </div>

              {/* 2 Essential Metrics Side by Side */}
              <div className="grid grid-cols-2 gap-3 sm:min-w-[260px]">
                <div className="glass-panel rounded-2xl p-3.5 space-y-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] text-blue-100 font-medium">Extras (+)</span>
                    <TrendingUp className="w-4 h-4 text-emerald-300 shrink-0" aria-hidden="true" />
                  </div>
                  <p className="text-xl font-extrabold tabular-nums">
                    +{formatMinutesToHHmm(currentCycle.totalPositiveOvertimeMinutes)}
                  </p>
                </div>

                <div className="glass-panel rounded-2xl p-3.5 space-y-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] text-blue-100 font-medium">Saídas (−)</span>
                    <TrendingDown className="w-4 h-4 text-amber-300 shrink-0" aria-hidden="true" />
                  </div>
                  <p className="text-xl font-extrabold tabular-nums">
                    -{formatMinutesToHHmm(currentCycle.totalNegativeDeficitMinutes)}
                  </p>
                </div>
              </div>
            </div>

            {/* Clean Cycle Timeline */}
            <div className="space-y-2.5 pt-1">
              <div className="flex items-center justify-between text-xs text-blue-100 tabular-nums">
                <span>Abriu {fmtBrDate(currentCycle.cycle.startDate)}</span>
                <span className="font-semibold">
                  {currentCycle.isClosingDay
                    ? `Fecha hoje (${fmtBrDate(currentCycle.cycle.endDate)})`
                    : `Fecha ${fmtBrDate(currentCycle.cycle.endDate)} · faltam ${currentCycle.daysRemaining}d`}
                </span>
              </div>
              <div className="w-full h-2 rounded-full bg-white/20 overflow-hidden">
                <div
                  className="h-full rounded-full bg-emerald-400 transition-all duration-300"
                  style={{ width: `${currentCycle.progressPercent}%` }}
                />
              </div>
              <p className="text-xs text-blue-50/95 flex items-center gap-2 pt-0.5">
                <CalendarClock className="w-4 h-4 text-blue-200 shrink-0" aria-hidden="true" />
                <span>
                  Em <strong>{fmtBrDate(currentCycle.cycle.nextResetDate)}</strong> o banco zera
                  para pagamento e inicia <strong>{currentCycle.cycle.nextCycleLabel}</strong>.
                </span>
              </p>
            </div>
          </section>

          {/* 4 Clickable Months of This Cycle */}
          <section className="space-y-3" aria-label="Meses deste ciclo">
            <div className="flex items-baseline justify-between gap-2">
              <h2 className="text-base font-bold text-[#1E293B]">
                Meses deste ciclo (4 meses)
              </h2>
              <span className="text-xs text-[#475569]">
                Toque em um mês para abrir no Ponto
              </span>
            </div>

            <div className="bg-white border border-[#E2E8F0] rounded-3xl divide-y divide-[#E2E8F0] overflow-hidden shadow-xs">
              {currentCycle.months.map((m, index) => {
                const delta = m.overtimeBankDeltaMinutes
                const hasEntries =
                  m.workedMonthMinutes > 0 ||
                  m.positiveOvertimeMinutes > 0 ||
                  m.negativeDeficitMinutes > 0
                const isFirst = index === 0
                const isLast = index === currentCycle.months.length - 1

                return (
                  <button
                    key={`${m.year}-${m.month}`}
                    type="button"
                    onClick={() => onOpenMonth(m.year, m.month)}
                    className="w-full min-h-16 px-5 py-3.5 flex items-center justify-between gap-3 text-left hover:bg-slate-50 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#2563EB]"
                  >
                    <div className="min-w-0 space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-sm font-bold text-[#1E293B] tabular-nums">
                          {MONTH_NAMES_FULL[m.month - 1]} {m.year}
                        </span>
                        {isFirst && (
                          <span className="px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200 text-[11px] font-semibold">
                            Início · Zera
                          </span>
                        )}
                        {isLast && (
                          <span className="px-2 py-0.5 rounded-full bg-amber-50 text-amber-800 border border-amber-200 text-[11px] font-semibold">
                            Fechamento
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-[#475569] tabular-nums">
                        {hasEntries
                          ? `${formatMinutesToHHmm(m.workedMonthMinutes)} trabalhadas · meta ${formatMinutesToHHmm(m.expectedMonthMinutes)}`
                          : 'Sem lançamentos ainda'}
                      </p>
                    </div>

                    <div className="flex items-center gap-2.5 shrink-0">
                      <span
                        className={`px-2.5 py-1 rounded-full text-xs font-bold tabular-nums ${
                          delta > 0
                            ? 'bg-emerald-100 text-emerald-800'
                            : delta < 0
                              ? 'bg-red-100 text-red-800'
                              : 'bg-slate-100 text-[#475569]'
                        }`}
                      >
                        {delta === 0 ? '0:00' : formatSignedMinutes(delta)}
                      </span>
                      <ChevronRight className="w-4 h-4 text-[#475569]" aria-hidden="true" />
                    </div>
                  </button>
                )
              })}
            </div>
          </section>

          {/* Subtle Rule Footer */}
          <p className="text-xs text-[#475569] px-1">
            Regra: ciclos de 4 meses (Fev–Mai, Jun–Set, Out–Jan). Ao fechar, as horas são pagas e
            o banco zera no dia 1º.
          </p>
        </div>
      ) : (
        <div className="space-y-5">
          {/* Clean Year Navigator */}
          <div className="bg-white border border-[#E2E8F0] rounded-2xl px-3 py-2 flex items-center justify-between shadow-xs">
            <button
              type="button"
              onClick={() => onSelectYear(yearSummary.year - 1)}
              aria-label="Ano anterior"
              className="w-11 h-11 rounded-xl flex items-center justify-center hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
            >
              <ChevronLeft className="w-5 h-5" aria-hidden="true" />
            </button>
            <div className="text-center">
              <h2 className="text-base sm:text-lg font-bold text-[#1E293B] tabular-nums">
                Histórico {yearSummary.year}
              </h2>
              <p className="text-xs text-[#475569]">
                Selecione um ciclo de 4 meses ou consulte todos os meses
              </p>
            </div>
            <button
              type="button"
              onClick={() => onSelectYear(yearSummary.year + 1)}
              aria-label="Próximo ano"
              className="w-11 h-11 rounded-xl flex items-center justify-center hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
            >
              <ChevronRight className="w-5 h-5" aria-hidden="true" />
            </button>
          </div>

          {/* 3 Clickable 4-Month Cycles for the Selected Year */}
          <div className="grid grid-cols-1 md:grid-cols-3 gap-3.5">
            {yearCycles.map((cs) => {
              const pill = cycleStatusPill(cs)
              const delta = cs.totalBankBalanceMinutes
              const isSelected = selectedHistoryCycle?.cycle.id === cs.cycle.id
              return (
                <button
                  key={cs.cycle.id}
                  type="button"
                  onClick={() => {
                    setSelectedCycleId(cs.cycle.id)
                    setHistoryFilter('CYCLE')
                  }}
                  className={`text-left bg-white rounded-2xl p-4 border transition-all space-y-3 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] ${
                    isSelected
                      ? 'border-[#2563EB] ring-2 ring-[#2563EB]/20 shadow-sm'
                      : 'border-[#E2E8F0] hover:border-[#2563EB]/50 shadow-xs'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="text-sm font-extrabold text-[#1E293B]">{cs.cycle.label}</p>
                      <p className="text-xs text-[#475569] tabular-nums">
                        {fmtShortBrDate(cs.cycle.startDate)} – {fmtShortBrDate(cs.cycle.endDate)}
                      </p>
                    </div>
                    <span className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold ${pill.className}`}>
                      {pill.label}
                    </span>
                  </div>

                  <div className="flex items-baseline justify-between pt-1">
                    <span className="text-xs text-[#475569]">Saldo final</span>
                    <span
                      className={`text-xl font-extrabold tabular-nums ${
                        delta > 0
                          ? 'text-emerald-700'
                          : delta < 0
                            ? 'text-[#DC2626]'
                            : 'text-[#475569]'
                      }`}
                    >
                      {delta === 0 ? '0:00' : formatSignedMinutes(delta)}
                    </span>
                  </div>
                </button>
              )
            })}
          </div>

          {/* Compact Bar Chart Highlighting Selected Cycle */}
          <div className="bg-white border border-[#E2E8F0] rounded-3xl p-5 sm:p-6 shadow-xs space-y-4">
            <div className="flex items-center justify-between flex-wrap gap-2">
              <div>
                <h3 className="text-sm font-bold text-[#1E293B]">
                  Saldo mensal em {yearSummary.year}
                </h3>
                <p className="text-xs text-[#475569]">
                  {selectedHistoryCycle
                    ? `Ciclo ${selectedHistoryCycle.cycle.label} em destaque`
                    : 'Toque em qualquer mês para abrir no Ponto'}
                </p>
              </div>
              <div className="flex items-center gap-4 text-xs text-[#475569]">
                <span className="flex items-center gap-1.5">
                  <span className="w-2.5 h-2.5 rounded-xs bg-emerald-500 inline-block" /> Positivo
                </span>
                <span className="flex items-center gap-1.5">
                  <span className="w-2.5 h-2.5 rounded-xs bg-[#DC2626] inline-block" /> Negativo
                </span>
              </div>
            </div>

            <div className="grid grid-cols-6 sm:grid-cols-12 gap-2 pt-2 items-end h-36">
              {yearSummary.months.map((m) => {
                const delta = m.overtimeBankDeltaMinutes
                const pct = Math.max(8, Math.round((Math.abs(delta) / maxAbsBank) * 100))
                const inSelectedCycle =
                  historyFilter === 'ALL' || highlightedCycleMonths.has(m.month)
                return (
                  <button
                    key={m.month}
                    type="button"
                    onClick={() => onOpenMonth(yearSummary.year, m.month)}
                    className={`flex flex-col items-center justify-end h-full gap-1.5 group transition-opacity ${
                      inSelectedCycle ? 'opacity-100' : 'opacity-35 hover:opacity-75'
                    }`}
                    title={`${MONTH_NAMES_FULL[m.month - 1]}: ${formatSignedMinutes(delta)}`}
                  >
                    <span className="text-[10px] font-bold tabular-nums text-[#475569] group-hover:text-[#1E293B]">
                      {delta === 0 ? '0:00' : formatSignedMinutes(delta)}
                    </span>
                    <div className="w-full flex-1 flex items-end justify-center px-1">
                      <div
                        className={`w-full max-w-8 rounded-t-lg transition-all duration-200 ${
                          delta > 0
                            ? 'bg-emerald-500 group-hover:bg-emerald-600'
                            : delta < 0
                              ? 'bg-[#DC2626] group-hover:bg-red-700'
                              : 'bg-slate-200'
                        }`}
                        style={{ height: delta === 0 ? '6px' : `${pct}%` }}
                      />
                    </div>
                    <span className="text-xs font-semibold text-[#475569] group-hover:text-[#2563EB]">
                      {MONTH_NAMES_SHORT[m.month - 1]}
                    </span>
                  </button>
                )
              })}
            </div>
          </div>

          {/* Filterable Month List (Selected 4-Month Cycle vs All 12 Months) */}
          <div className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setHistoryFilter('CYCLE')}
                  className={`min-h-10 px-3.5 rounded-full text-xs font-bold border transition-colors ${
                    historyFilter === 'CYCLE'
                      ? 'bg-[#2563EB] text-white border-[#2563EB]'
                      : 'bg-white text-[#475569] border-[#E2E8F0] hover:bg-slate-50'
                  }`}
                >
                  Ciclo selecionado (4 meses)
                </button>
                <button
                  type="button"
                  onClick={() => setHistoryFilter('ALL')}
                  className={`min-h-10 px-3.5 rounded-full text-xs font-bold border transition-colors ${
                    historyFilter === 'ALL'
                      ? 'bg-[#2563EB] text-white border-[#2563EB]'
                      : 'bg-white text-[#475569] border-[#E2E8F0] hover:bg-slate-50'
                  }`}
                >
                  Todos os 12 meses
                </button>
              </div>
              {selectedHistoryCycle && historyFilter === 'CYCLE' && (
                <span className="text-xs text-[#475569] tabular-nums">
                  Zera e paga em {fmtBrDate(selectedHistoryCycle.cycle.nextResetDate)}
                </span>
              )}
            </div>

            <div className="bg-white border border-[#E2E8F0] rounded-3xl divide-y divide-[#E2E8F0] overflow-hidden shadow-xs">
              {(historyFilter === 'CYCLE' && selectedHistoryCycle
                ? selectedHistoryCycle.months
                : yearSummary.months
              ).map((m) => {
                const delta = m.overtimeBankDeltaMinutes
                const tag = cycleTagForMonth(m.month)
                return (
                  <button
                    key={`${m.year}-${m.month}`}
                    type="button"
                    onClick={() => onOpenMonth(m.year, m.month)}
                    className="w-full min-h-16 px-5 py-3.5 flex items-center justify-between gap-3 text-left hover:bg-slate-50 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#2563EB]"
                  >
                    <div className="min-w-0 space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-sm font-bold text-[#1E293B] tabular-nums">
                          {MONTH_NAMES_FULL[m.month - 1]} {m.year}
                        </span>
                        <span className="px-2 py-0.5 rounded-full bg-[#E9EFF8] text-[#475569] text-[11px] font-semibold">
                          {tag.label}
                        </span>
                      </div>
                      <p className="text-xs text-[#475569] tabular-nums">
                        {formatMinutesToHHmm(m.workedMonthMinutes)} trabalhadas · meta{' '}
                        {formatMinutesToHHmm(m.expectedMonthMinutes)} ({m.requiredWorkdays} úteis)
                      </p>
                    </div>

                    <div className="flex items-center gap-2.5 shrink-0">
                      <span
                        className={`px-2.5 py-1 rounded-full text-xs font-bold tabular-nums ${
                          delta > 0
                            ? 'bg-emerald-100 text-emerald-800'
                            : delta < 0
                              ? 'bg-red-100 text-red-800'
                              : 'bg-slate-100 text-[#475569]'
                        }`}
                      >
                        {delta === 0 ? '0:00' : formatSignedMinutes(delta)}
                      </span>
                      <ChevronRight className="w-4 h-4 text-[#475569]" aria-hidden="true" />
                    </div>
                  </button>
                )
              })}
            </div>
          </div>

          {/* Discreet Annual Total Footer (not competing with cycle balance) */}
          <p className="text-xs text-[#475569] tabular-nums px-1">
            Total trabalhado no ano: {formatMinutesToHHmm(yearSummary.totalWorkedMinutes)} ·
            Extras somadas no ano: +{formatMinutesToHHmm(yearSummary.totalPositiveOvertimeMinutes)}
          </p>
        </div>
      )}
    </div>
  )
}
