import { useEffect, useMemo, useState } from 'react'
import {
  Calendar,
  CalendarCheck,
  CalendarClock,
  ChevronLeft,
  ChevronRight,
  Coffee,
  Edit3,
  FileText,
  LogIn,
  LogOut,
  CheckCircle2
} from 'lucide-react'
import { holidaysForMonth } from '../lib/holidays'
import {
  DayTypeLabels,
  vacationPeriodContains,
  type DayRecord,
  type DefaultTimes,
  type MonthBalanceSummary,
  type MonthRecord,
  type OvertimeCycleSummary,
  type VacationPeriod
} from '../lib/models'
import {
  dayOfWeekUtc,
  daysInMonth,
  effectiveAutoHoliday,
  effectiveDayType,
  expectedDailyMinutes,
  formatMinutesToHHmm,
  formatSignedMinutes,
  toIsoDate,
  totalDayMinutes
} from '../lib/timeUtils'
import { DayEditorModal } from './DayEditorModal'

type DayFilter = 'ALL' | 'LOGGED' | 'PENDING' | 'HOLIDAYS'

const MONTH_NAMES = [
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro'
]
const SHORT_WEEKDAYS = ['DOM', 'SEG', 'TER', 'QUA', 'QUI', 'SEX', 'SÁB']

interface PontoPageProps {
  year: number
  monthNum: number
  monthRecord: MonthRecord
  defaults: DefaultTimes
  vacations: VacationPeriod[]
  monthSummary: MonthBalanceSummary
  currentCycle?: OvertimeCycleSummary
  onPreviousMonth: () => void
  onNextMonth: () => void
  onJumpCurrentMonth: () => void
  onPunchNow: () => void
  onUpdateDay: (record: DayRecord) => void
  onMoveHoliday: (fromDate: string, toDate: string, holidayName: string) => void
  onFillWeekdays: () => void
}

export function PontoPage({
  year,
  monthNum,
  monthRecord,
  defaults,
  vacations,
  monthSummary,
  currentCycle,
  onPreviousMonth,
  onNextMonth,
  onJumpCurrentMonth,
  onPunchNow,
  onUpdateDay,
  onMoveHoliday,
  onFillWeekdays
}: PontoPageProps) {
  const [filter, setFilter] = useState<DayFilter>('ALL')
  const [editingDay, setEditingDay] = useState<DayRecord | null>(null)
  const [showFillConfirm, setShowFillConfirm] = useState(false)
  const [clockNow, setClockNow] = useState(() => new Date())

  useEffect(() => {
    const id = window.setInterval(() => setClockNow(new Date()), 15_000)
    return () => window.clearInterval(id)
  }, [])

  const todayYear = clockNow.getFullYear()
  const todayMonth = clockNow.getMonth() + 1
  const todayDay = clockNow.getDate()
  const isCurrentMonth = year === todayYear && monthNum === todayMonth

  const byDay = useMemo(() => {
    const map = new Map<number, DayRecord>()
    for (const d of monthRecord.days) map.set(d.day, d)
    return map
  }, [monthRecord])

  const monthHolidays = useMemo(() => holidaysForMonth(year, monthNum), [year, monthNum])
  const totalMonthDays = daysInMonth(year, monthNum)

  const filteredDays = useMemo(() => {
    const list: number[] = []
    for (let day = 1; day <= totalMonthDays; day++) {
      const rec = byDay.get(day)
      const iso = toIsoDate(year, monthNum, day)
      const isVac = vacations.some((v) => vacationPeriodContains(v, iso))
      const effType = effectiveDayType(rec, monthHolidays.get(day), isVac)
      const hasData =
        rec != null &&
        (Boolean(rec.entrada) ||
          Boolean(rec.almocoInicio) ||
          Boolean(rec.almocoFim) ||
          Boolean(rec.saida) ||
          Boolean(rec.observacao.trim()) ||
          rec.type !== 'NORMAL')
      const isComplete = rec != null && totalDayMinutes(rec) != null
      const dow = dayOfWeekUtc(year, monthNum, day)
      const isWeekday = dow !== 0 && dow !== 6

      if (filter === 'ALL') list.push(day)
      else if (filter === 'LOGGED' && hasData) list.push(day)
      else if (filter === 'PENDING' && isWeekday && !isComplete && effType === 'NORMAL') list.push(day)
      else if (filter === 'HOLIDAYS' && effType !== 'NORMAL') list.push(day)
    }
    return list
  }, [totalMonthDays, byDay, year, monthNum, vacations, monthHolidays, filter])

  // Today Hero metrics
  const todayRecord: DayRecord = byDay.get(todayDay) ?? {
    day: todayDay,
    entrada: null,
    almocoInicio: null,
    almocoFim: null,
    saida: null,
    observacao: '',
    type: 'NORMAL'
  }
  const todayIso = toIsoDate(year, monthNum, todayDay)
  const isTodayVac = vacations.some((v) => vacationPeriodContains(v, todayIso))
  const todayActiveHoliday = effectiveAutoHoliday(todayRecord, monthHolidays.get(todayDay))
  const todayEffType = effectiveDayType(todayRecord, monthHolidays.get(todayDay), isTodayVac)

  const nextStepIdx = !todayRecord.entrada
    ? 0
    : !todayRecord.almocoInicio
      ? 1
      : !todayRecord.almocoFim
        ? 2
        : !todayRecord.saida
          ? 3
          : 4

  const todayStatus =
    todayEffType === 'FERIAS'
      ? 'Em férias'
      : todayEffType === 'ATESTADO'
        ? 'Atestado médico'
        : todayEffType === 'FOLGA'
          ? 'Dia de folga'
          : todayEffType === 'FERIADO'
            ? todayActiveHoliday?.name || 'Feriado'
            : nextStepIdx === 0
              ? 'Aguardando entrada'
              : nextStepIdx === 1
                ? 'Em expediente'
                : nextStepIdx === 2
                  ? 'Em intervalo'
                  : nextStepIdx === 3
                    ? 'Retorno registrado'
                    : 'Jornada concluída'

  const ctaInfo =
    nextStepIdx === 0
      ? { label: 'Registrar Entrada', icon: LogIn, canPunch: true }
      : nextStepIdx === 1
        ? { label: 'Início do Almoço', icon: Coffee, canPunch: true }
        : nextStepIdx === 2
          ? { label: 'Fim do Almoço', icon: Coffee, canPunch: true }
          : nextStepIdx === 3
            ? { label: 'Registrar Saída', icon: LogOut, canPunch: true }
            : { label: 'Dia completo', icon: CheckCircle2, canPunch: false }

  const dailyTargetMin = expectedDailyMinutes(defaults)
  const todayWorkedMin = totalDayMinutes(todayRecord)
  const todayProgress =
    todayWorkedMin != null && todayWorkedMin >= 0
      ? Math.min(100, Math.round((todayWorkedMin / Math.max(60, dailyTargetMin)) * 100))
      : nextStepIdx === 0
        ? 0
        : Math.round((nextStepIdx / 4) * 75)

  const goalProgress =
    monthSummary.expectedMonthMinutes > 0
      ? Math.min(100, Math.round((monthSummary.workedMonthMinutes / monthSummary.expectedMonthMinutes) * 100))
      : 100

  const bankDelta = monthSummary.overtimeBankDeltaMinutes
  const CtaIcon = ctaInfo.icon

  return (
    <div className="space-y-5 pb-20 lg:pb-6">
      {/* Month Navigator */}
      <div className="bg-white border border-[#E2E8F0] rounded-2xl px-3 py-2 flex items-center justify-between shadow-xs">
        <button
          type="button"
          onClick={onPreviousMonth}
          aria-label="Mês anterior"
          className="w-11 h-11 rounded-xl flex items-center justify-center hover:bg-slate-100 text-[#1E293B]"
        >
          <ChevronLeft className="w-5 h-5" />
        </button>

        <div className="flex items-center gap-2.5">
          <h2 className="text-base sm:text-lg font-bold text-[#1E293B]">
            {MONTH_NAMES[monthNum - 1]} {year}
          </h2>
          {!isCurrentMonth && (
            <button
              type="button"
              onClick={onJumpCurrentMonth}
              className="px-3 py-1 rounded-full bg-blue-50 text-[#2563EB] text-xs font-semibold hover:bg-blue-100"
            >
              Hoje
            </button>
          )}
        </div>

        <button
          type="button"
          onClick={onNextMonth}
          aria-label="Próximo mês"
          className="w-11 h-11 rounded-xl flex items-center justify-center hover:bg-slate-100 text-[#1E293B]"
        >
          <ChevronRight className="w-5 h-5" />
        </button>
      </div>

      {/* Top Dashboard Cards Grid */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        {isCurrentMonth && (
          <div className="xl:col-span-6 hero-gradient text-white rounded-3xl p-6 shadow-md border border-white/20 space-y-5">
            <div className="flex items-start justify-between gap-3">
              <div className="space-y-1.5">
                <span className="inline-flex items-center gap-2 px-3 py-1 rounded-full glass-panel text-xs font-semibold">
                  <span className="w-2 h-2 rounded-full bg-emerald-300" />
                  {todayStatus}
                </span>
                <p className="text-sm text-blue-100">
                  {String(todayDay).padStart(2, '0')} de {MONTH_NAMES[monthNum - 1].toLowerCase()} de {year}
                </p>
              </div>
              <div className="flex items-center gap-1.5">
                <span className="text-3xl font-extrabold tabular-nums tracking-tight">
                  {String(clockNow.getHours()).padStart(2, '0')}:
                  {String(clockNow.getMinutes()).padStart(2, '0')}
                </span>
                <button
                  type="button"
                  onClick={() => setEditingDay(todayRecord)}
                  aria-label="Editar horários de hoje"
                  className="w-11 h-11 rounded-xl flex items-center justify-center hover:bg-white/15"
                >
                  <Edit3 className="w-5 h-5" />
                </button>
              </div>
            </div>

            <div className="glass-panel rounded-2xl p-4 space-y-3">
              <div className="grid grid-cols-4 gap-2 text-center">
                {[
                  { label: 'Entrada', val: todayRecord.entrada, next: nextStepIdx === 0 },
                  { label: 'Alm. Ini', val: todayRecord.almocoInicio, next: nextStepIdx === 1 },
                  { label: 'Alm. Fim', val: todayRecord.almocoFim, next: nextStepIdx === 2 },
                  { label: 'Saída', val: todayRecord.saida, next: nextStepIdx === 3 }
                ].map((slot) => (
                  <div key={slot.label} className="space-y-1">
                    <p className={`text-[11px] ${slot.next ? 'text-white font-semibold' : 'text-blue-100/80'}`}>
                      {slot.label}
                    </p>
                    <div
                      className={`py-1 px-1.5 rounded-lg text-sm font-bold tabular-nums ${
                        slot.val
                          ? 'bg-white/20 text-white'
                          : slot.next
                            ? 'bg-white/10 border border-white/50 text-white'
                            : 'text-blue-100/75'
                      }`}
                    >
                      {slot.val || '--:--'}
                    </div>
                  </div>
                ))}
              </div>

              <div className="space-y-1.5">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-blue-100/85">Jornada (máx. 10:00/dia)</span>
                  <span className="font-bold tabular-nums">
                    {todayWorkedMin != null && todayWorkedMin >= 0
                      ? `${formatMinutesToHHmm(todayWorkedMin)} / ${formatMinutesToHHmm(dailyTargetMin)}`
                      : `Meta ${formatMinutesToHHmm(dailyTargetMin)}`}
                  </span>
                </div>
                <div className="w-full h-2 rounded-full bg-white/25 overflow-hidden">
                  <div
                    className={`h-full rounded-full transition-all duration-300 ${
                      nextStepIdx === 4 ? 'bg-emerald-300' : 'bg-white'
                    }`}
                    style={{ width: `${todayProgress}%` }}
                  />
                </div>
              </div>
            </div>

            <button
              type="button"
              disabled={!ctaInfo.canPunch}
              onClick={onPunchNow}
              className={`w-full h-13 rounded-2xl font-bold text-sm flex items-center justify-center gap-2 transition-all duration-200 ${
                ctaInfo.canPunch
                  ? 'bg-[#EA580C] text-black hover:opacity-95 shadow-md'
                  : 'glass-panel text-white opacity-90'
              }`}
            >
              <CtaIcon className="w-5 h-5" />
              {ctaInfo.label}
            </button>
          </div>
        )}

        {/* Monthly Balance Card */}
        <div
          className={`${
            isCurrentMonth ? 'xl:col-span-6' : 'xl:col-span-12'
          } bg-white border border-[#E2E8F0] rounded-3xl p-6 shadow-xs flex flex-col justify-between space-y-4`}
        >
          <div className="space-y-4">
            <div className="flex items-start justify-between gap-3 flex-wrap">
              <div>
                <p className="text-xs font-medium text-[#475569]">
                  Meta do mês (descontando feriados/FDS)
                </p>
                <div className="flex items-baseline gap-2 mt-1">
                  <span className="text-3xl font-extrabold text-[#2563EB] tabular-nums">
                    {formatMinutesToHHmm(monthSummary.workedMonthMinutes)}
                  </span>
                  <span className="text-sm font-semibold text-[#475569] tabular-nums">
                    / {formatMinutesToHHmm(monthSummary.expectedMonthMinutes)}
                  </span>
                </div>
              </div>

              <div
                className={`px-3.5 py-2 rounded-xl text-right ${
                  bankDelta > 0
                    ? 'bg-emerald-50 text-emerald-800 border border-emerald-200'
                    : bankDelta < 0
                      ? 'bg-red-50 text-red-800 border border-red-200'
                      : 'bg-slate-100 text-[#475569]'
                }`}
              >
                <p className="text-[11px] font-semibold">
                  {bankDelta > 0 ? 'Banco positivo' : bankDelta < 0 ? 'Banco negativo' : 'Banco zerado'}
                </p>
                <p className="text-lg font-extrabold tabular-nums">
                  {formatSignedMinutes(bankDelta)}
                </p>
              </div>
            </div>

            <div className="w-full h-2.5 rounded-full bg-[#E9EFF8] overflow-hidden">
              <div
                className="h-full rounded-full bg-[#2563EB] transition-all duration-300"
                style={{ width: `${goalProgress}%` }}
              />
            </div>

            <div className="flex flex-wrap gap-2">
              <span className="px-2.5 py-1 rounded-full bg-[#E9EFF8] text-xs font-semibold text-[#475569] tabular-nums">
                {monthSummary.requiredWorkdays} dias úteis
              </span>
              {monthSummary.holidaysCount > 0 && (
                <span className="px-2.5 py-1 rounded-full bg-amber-50 border border-amber-200 text-xs font-semibold text-amber-800 tabular-nums">
                  {monthSummary.holidaysCount} feriado(s) BR/SP
                </span>
              )}
              {monthSummary.excusedDaysCount > 0 && (
                <span className="px-2.5 py-1 rounded-full bg-blue-50 border border-blue-200 text-xs font-semibold text-[#2563EB] tabular-nums">
                  {monthSummary.excusedDaysCount} folga/atestado/férias
                </span>
              )}
              <span className="px-2.5 py-1 rounded-full bg-[#E9EFF8] text-xs font-semibold text-[#475569] tabular-nums">
                Extras: {formatMinutesToHHmm(monthSummary.positiveOvertimeMinutes)}
              </span>
              {monthSummary.negativeDeficitMinutes > 0 && (
                <span className="px-2.5 py-1 rounded-full bg-red-50 text-xs font-semibold text-red-700 tabular-nums">
                  Saídas cedo: -{formatMinutesToHHmm(monthSummary.negativeDeficitMinutes)}
                </span>
              )}
            </div>

            {currentCycle && (
              <div
                className={`rounded-2xl px-3.5 py-2.5 border text-xs flex items-start gap-2.5 ${
                  currentCycle.isClosingSoon
                    ? 'bg-amber-50 border-amber-200 text-amber-900'
                    : currentCycle.isResetDay
                      ? 'bg-emerald-50 border-emerald-200 text-emerald-900'
                      : 'bg-[#E9EFF8]/60 border-[#E2E8F0] text-[#475569]'
                }`}
              >
                <CalendarClock className="w-4 h-4 shrink-0 mt-0.5" aria-hidden="true" />
                <div className="space-y-0.5">
                  <p className="font-bold tabular-nums">
                    Ciclo {currentCycle.cycle.shortLabel} · fecha em{' '}
                    {currentCycle.cycle.endDate.split('-').reverse().join('/')} ·{' '}
                    {currentCycle.isClosingDay
                      ? 'Fecha hoje!'
                      : currentCycle.isResetDay
                        ? 'Novo ciclo iniciado hoje (banco zerado)'
                        : `Faltam ${currentCycle.daysRemaining} dia(s)`}
                  </p>
                  <p className="text-[11px] opacity-90 tabular-nums">
                    Saldo do ciclo: <strong>{formatSignedMinutes(currentCycle.totalBankBalanceMinutes)}</strong>{' '}
                    · Zera e paga em {currentCycle.cycle.nextResetDate.split('-').reverse().join('/')}
                  </p>
                </div>
              </div>
            )}
          </div>

          <button
            type="button"
            onClick={() => setShowFillConfirm(true)}
            className="w-full min-h-12 px-4 rounded-xl border-2 border-[#2563EB] text-[#2563EB] font-bold text-sm hover:bg-blue-50 transition-colors flex items-center justify-center gap-2"
          >
            <CalendarCheck className="w-4 h-4" />
            Preencher dias úteis
          </button>
        </div>
      </div>

      {/* Filters & Section Title */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 pt-1">
        <h3 className="text-base font-bold text-[#1E293B]">Registros do mês</h3>
        <div className="flex flex-wrap gap-2">
          {(
            [
              { id: 'ALL', label: 'Todos' },
              { id: 'LOGGED', label: 'Lançados' },
              { id: 'PENDING', label: 'Pendentes' },
              { id: 'HOLIDAYS', label: 'Feriados / Abonos' }
            ] as { id: DayFilter; label: string }[]
          ).map((f) => {
            const active = filter === f.id
            return (
              <button
                key={f.id}
                type="button"
                onClick={() => setFilter(f.id)}
                className={`px-3.5 py-1.5 rounded-full text-xs font-semibold border transition-colors ${
                  active
                    ? 'bg-[#2563EB] text-white border-[#2563EB]'
                    : 'bg-white text-[#475569] border-[#E2E8F0] hover:bg-slate-50'
                }`}
              >
                {f.label}
              </button>
            )
          })}
        </div>
      </div>

      {/* Days List */}
      {filteredDays.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-2xl p-10 text-center text-sm text-[#475569]">
          Nenhum dia encontrado neste filtro.
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-2.5">
          {filteredDays.map((day) => {
            const rec: DayRecord = byDay.get(day) ?? {
              day,
              entrada: null,
              almocoInicio: null,
              almocoFim: null,
              saida: null,
              observacao: '',
              type: 'NORMAL'
            }
            const dow = dayOfWeekUtc(year, monthNum, day)
            const isWeekend = dow === 0 || dow === 6
            const iso = toIsoDate(year, monthNum, day)
            const isVac = vacations.some((v) => vacationPeriodContains(v, iso))
            const activeHol = effectiveAutoHoliday(rec, monthHolidays.get(day))
            const effType = effectiveDayType(rec, monthHolidays.get(day), isVac)
            const isToday = isCurrentMonth && day === todayDay

            const dayTotal = totalDayMinutes(rec)
            const hasAnyTime = Boolean(rec.entrada || rec.almocoInicio || rec.almocoFim || rec.saida)
            const dayReq = isWeekend || effType !== 'NORMAL' ? 0 : dailyTargetMin
            const delta = dayTotal != null && dayTotal >= 0 ? dayTotal - dayReq : null

            const captionParts: string[] = []
            if (effType === 'FERIADO' && activeHol) {
              captionParts.push(activeHol.name)
            } else if (effType !== 'NORMAL') {
              captionParts.push(DayTypeLabels[effType])
            }
            if (rec.observacao.trim()) {
              captionParts.push(rec.observacao.trim())
            }
            const caption = captionParts.join(' · ')

            return (
              <button
                key={day}
                type="button"
                onClick={() => setEditingDay(rec)}
                className={`w-full text-left rounded-2xl p-3.5 sm:px-4 transition-all duration-150 border ${
                  isToday
                    ? 'bg-white border-2 border-[#2563EB] shadow-sm'
                    : isWeekend || effType !== 'NORMAL'
                      ? 'bg-slate-50/90 border-[#E2E8F0] hover:bg-white'
                      : 'bg-white border-[#E2E8F0] hover:border-blue-300'
                }`}
              >
                <div className="flex items-center gap-3 sm:gap-4">
                  {/* Date badge */}
                  <div
                    className={`w-12 py-1.5 rounded-xl text-center shrink-0 ${
                      isToday
                        ? 'bg-[#2563EB] text-white'
                        : effType === 'FERIADO'
                          ? 'bg-amber-100 text-amber-900'
                          : effType !== 'NORMAL'
                            ? 'bg-blue-100 text-blue-900'
                            : isWeekend
                              ? 'bg-slate-200 text-slate-700'
                              : 'bg-[#E9EFF8] text-[#1E293B]'
                    }`}
                  >
                    <p className="text-base font-extrabold leading-tight tabular-nums">
                      {String(day).padStart(2, '0')}
                    </p>
                    <p className="text-[10px] font-bold tracking-wide opacity-90">
                      {SHORT_WEEKDAYS[dow]}
                    </p>
                  </div>

                  {/* Times 4-col */}
                  <div className="flex-1 grid grid-cols-4 gap-1 sm:gap-3 text-center">
                    {[
                      { k: 'Entr', v: rec.entrada },
                      { k: 'A.Ini', v: rec.almocoInicio },
                      { k: 'A.Fim', v: rec.almocoFim },
                      { k: 'Saída', v: rec.saida }
                    ].map((cell) => (
                      <div key={cell.k}>
                        <p className="text-[10px] font-semibold text-[#475569]/80">{cell.k}</p>
                        <p
                          className={`text-xs sm:text-sm tabular-nums ${
                            cell.v ? 'font-bold text-[#1E293B]' : 'text-slate-400'
                          }`}
                        >
                          {cell.v || '--:--'}
                        </p>
                      </div>
                    ))}
                  </div>

                  {/* Total & Delta */}
                  <div className="w-20 text-right shrink-0 space-y-0.5">
                    {dayTotal != null && dayTotal >= 0 ? (
                      <>
                        <span className="inline-block px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 text-xs font-bold tabular-nums">
                          {formatMinutesToHHmm(dayTotal)}
                        </span>
                        {delta != null && delta !== 0 && (
                          <p
                            className={`text-[11px] font-bold tabular-nums ${
                              delta < 0 ? 'text-[#DC2626]' : 'text-emerald-700'
                            }`}
                          >
                            {formatSignedMinutes(delta)}
                          </p>
                        )}
                      </>
                    ) : hasAnyTime ? (
                      <span className="inline-block px-2 py-0.5 rounded-full bg-amber-100 text-amber-800 text-xs font-bold">
                        Aberto
                      </span>
                    ) : effType !== 'NORMAL' ? (
                      <span className="inline-block px-2 py-0.5 rounded-full bg-slate-200/80 text-slate-800 text-[11px] font-semibold">
                        {DayTypeLabels[effType]}
                      </span>
                    ) : (
                      <span className="text-slate-300 font-bold">—</span>
                    )}
                  </div>
                </div>

                {caption && (
                  <div
                    className={`mt-2.5 px-2.5 py-1.5 rounded-lg text-xs flex items-center gap-1.5 ${
                      effType === 'FERIADO'
                        ? 'bg-amber-50 text-amber-900'
                        : 'bg-[#E9EFF8] text-[#1E293B]'
                    }`}
                  >
                    {effType === 'FERIADO' ? (
                      <Calendar className="w-3.5 h-3.5 shrink-0" />
                    ) : (
                      <FileText className="w-3.5 h-3.5 shrink-0" />
                    )}
                    <span className="truncate">{caption}</span>
                  </div>
                )}
              </button>
            )
          })}
        </div>
      )}

      {/* Day Editor Modal */}
      {editingDay && (
        <DayEditorModal
          year={year}
          month={monthNum}
          initialRecord={editingDay}
          autoHoliday={monthHolidays.get(editingDay.day)}
          isVacationDay={vacations.some((v) =>
            vacationPeriodContains(v, toIsoDate(year, monthNum, editingDay.day))
          )}
          defaults={defaults}
          onDismiss={() => setEditingDay(null)}
          onSave={(updated) => {
            onUpdateDay(updated)
            setEditingDay(null)
          }}
          onMoveHoliday={onMoveHoliday}
        />
      )}

      {/* Confirm Fill Weekdays */}
      {showFillConfirm && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-md w-full p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <div className="flex items-center gap-3">
              <div className="w-11 h-11 rounded-xl bg-blue-50 flex items-center justify-center text-[#2563EB]">
                <CalendarCheck className="w-5 h-5" />
              </div>
              <h3 className="text-lg font-bold">Preencher dias úteis</h3>
            </div>
            <p className="text-sm text-[#475569] leading-relaxed">
              Preencher todos os dias úteis vazios de <strong>{MONTH_NAMES[monthNum - 1]} {year}</strong>{' '}
              com o horário padrão ({defaults.entrada} – {defaults.almocoInicio} / {defaults.almocoFim} –{' '}
              {defaults.saida})?
              <br />
              <br />
              Fins de semana, feriados (BR/SP), folgas, atestados e férias serão ignorados.
            </p>
            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setShowFillConfirm(false)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={() => {
                  setShowFillConfirm(false)
                  onFillWeekdays()
                }}
                className="px-4 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold hover:bg-blue-700"
              >
                Preencher
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
