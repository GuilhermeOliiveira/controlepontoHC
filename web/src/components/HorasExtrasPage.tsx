import { ChevronLeft, ChevronRight, TrendingUp, TrendingDown } from 'lucide-react'
import type { YearOvertimeSummary } from '../lib/models'
import { formatMinutesToHHmm, formatSignedMinutes } from '../lib/timeUtils'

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
  onSelectYear: (year: number) => void
  onOpenMonth: (year: number, month: number) => void
}

export function HorasExtrasPage({
  yearSummary,
  onSelectYear,
  onOpenMonth
}: HorasExtrasPageProps) {
  const bankTotal = yearSummary.totalBankBalanceMinutes
  const maxAbsBank = Math.max(
    60,
    ...yearSummary.months.map((m) => Math.abs(m.overtimeBankDeltaMinutes))
  )

  return (
    <div className="space-y-5 pb-20 lg:pb-6">
      {/* Year Navigator */}
      <div className="bg-white border border-[#E2E8F0] rounded-2xl px-3 py-2 flex items-center justify-between shadow-xs">
        <button
          type="button"
          onClick={() => onSelectYear(yearSummary.year - 1)}
          aria-label="Ano anterior"
          className="w-11 h-11 rounded-xl flex items-center justify-center hover:bg-slate-100"
        >
          <ChevronLeft className="w-5 h-5" />
        </button>
        <div className="text-center">
          <h2 className="text-base sm:text-lg font-bold text-[#1E293B] tabular-nums">
            Consolidado {yearSummary.year}
          </h2>
          <p className="text-xs text-[#475569]">Horas extras e banco de horas anual</p>
        </div>
        <button
          type="button"
          onClick={() => onSelectYear(yearSummary.year + 1)}
          aria-label="Próximo ano"
          className="w-11 h-11 rounded-xl flex items-center justify-center hover:bg-slate-100"
        >
          <ChevronRight className="w-5 h-5" />
        </button>
      </div>

      {/* Annual Hero Summary */}
      <div className="hero-gradient text-white rounded-3xl p-6 shadow-md border border-white/20 grid grid-cols-1 md:grid-cols-4 gap-4">
        <div className="md:col-span-2 space-y-1">
          <p className="text-xs text-blue-100 font-medium">Saldo líquido do banco no ano</p>
          <p className="text-4xl font-extrabold tabular-nums">
            {formatSignedMinutes(bankTotal)}
          </p>
          <p className="text-xs text-blue-100/85 tabular-nums">
            Trabalhado: {formatMinutesToHHmm(yearSummary.totalWorkedMinutes)} / Meta anual:{' '}
            {formatMinutesToHHmm(yearSummary.totalExpectedMinutes)}
          </p>
        </div>

        <div className="glass-panel rounded-2xl p-4 flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs text-blue-100">Horas extras (+)</span>
            <TrendingUp className="w-4 h-4 text-emerald-300" />
          </div>
          <p className="text-2xl font-extrabold tabular-nums mt-2">
            +{formatMinutesToHHmm(yearSummary.totalPositiveOvertimeMinutes)}
          </p>
        </div>

        <div className="glass-panel rounded-2xl p-4 flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs text-blue-100">Saídas antecipadas (-)</span>
            <TrendingDown className="w-4 h-4 text-amber-300" />
          </div>
          <p className="text-2xl font-extrabold tabular-nums mt-2">
            -{formatMinutesToHHmm(yearSummary.totalNegativeDeficitMinutes)}
          </p>
        </div>
      </div>

      {/* Bar Chart */}
      <div className="bg-white border border-[#E2E8F0] rounded-3xl p-6 shadow-xs space-y-4">
        <div className="flex items-center justify-between flex-wrap gap-2">
          <div>
            <h3 className="text-base font-bold text-[#1E293B]">Saldo mensal de horas</h3>
            <p className="text-xs text-[#475569]">
              Toque em qualquer mês para abrir o detalhamento diário
            </p>
          </div>
          <div className="flex items-center gap-4 text-xs text-[#475569]">
            <span className="flex items-center gap-1.5">
              <span className="w-3 h-3 rounded-xs bg-emerald-500 inline-block" /> Positivo
            </span>
            <span className="flex items-center gap-1.5">
              <span className="w-3 h-3 rounded-xs bg-[#DC2626] inline-block" /> Negativo
            </span>
          </div>
        </div>

        <div className="grid grid-cols-6 sm:grid-cols-12 gap-2 pt-2 items-end h-44">
          {yearSummary.months.map((m) => {
            const delta = m.overtimeBankDeltaMinutes
            const pct = Math.max(8, Math.round((Math.abs(delta) / maxAbsBank) * 100))
            return (
              <button
                key={m.month}
                type="button"
                onClick={() => onOpenMonth(yearSummary.year, m.month)}
                className="flex flex-col items-center justify-end h-full gap-1.5 group"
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

      {/* Detailed Monthly Table */}
      <div className="bg-white border border-[#E2E8F0] rounded-3xl overflow-hidden shadow-xs">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-[#E9EFF8]/60 border-b border-[#E2E8F0] text-xs font-bold text-[#475569]">
                <th className="py-3 px-4">Mês</th>
                <th className="py-3 px-4">Úteis / Feriados</th>
                <th className="py-3 px-4">Trabalhado / Meta</th>
                <th className="py-3 px-4">Extras / Saídas cedo</th>
                <th className="py-3 px-4 text-right">Saldo Banco</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0] text-sm">
              {yearSummary.months.map((m) => {
                const delta = m.overtimeBankDeltaMinutes
                return (
                  <tr
                    key={m.month}
                    onClick={() => onOpenMonth(yearSummary.year, m.month)}
                    className="hover:bg-slate-50 cursor-pointer transition-colors"
                  >
                    <td className="py-3 px-4 font-bold text-[#1E293B]">
                      {MONTH_NAMES_FULL[m.month - 1]}
                    </td>
                    <td className="py-3 px-4 text-xs text-[#475569] tabular-nums">
                      {m.requiredWorkdays} úteis · {m.holidaysCount} fer.
                    </td>
                    <td className="py-3 px-4 tabular-nums">
                      <span className="font-semibold text-[#1E293B]">
                        {formatMinutesToHHmm(m.workedMonthMinutes)}
                      </span>{' '}
                      <span className="text-xs text-[#475569]">
                        / {formatMinutesToHHmm(m.expectedMonthMinutes)}
                      </span>
                    </td>
                    <td className="py-3 px-4 text-xs tabular-nums">
                      <span className="text-emerald-700 font-semibold">
                        +{formatMinutesToHHmm(m.positiveOvertimeMinutes)}
                      </span>
                      {' · '}
                      <span className="text-[#DC2626] font-semibold">
                        -{formatMinutesToHHmm(m.negativeDeficitMinutes)}
                      </span>
                    </td>
                    <td className="py-3 px-4 text-right">
                      <span
                        className={`inline-block px-2.5 py-0.5 rounded-full text-xs font-bold tabular-nums ${
                          delta > 0
                            ? 'bg-emerald-100 text-emerald-800'
                            : delta < 0
                              ? 'bg-red-100 text-red-800'
                              : 'bg-slate-100 text-[#475569]'
                        }`}
                      >
                        {formatSignedMinutes(delta)}
                      </span>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}
