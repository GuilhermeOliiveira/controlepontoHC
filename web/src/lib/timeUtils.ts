import { holidaysForMonth, type Holiday } from './holidays'
import {
  vacationPeriodContains,
  type DayRecord,
  type DayType,
  type DefaultTimes,
  type MonthBalanceSummary,
  type MonthRecord,
  type OvertimeCycleDefinition,
  type OvertimeCycleStatus,
  type OvertimeCycleSummary,
  type VacationPeriod,
  type YearOvertimeSummary
} from './models'

export const MAX_DAILY_MINUTES = 10 * 60

export function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

export function toIsoDate(year: number, month: number, day: number): string {
  return `${year}-${pad2(month)}-${pad2(day)}`
}

export function daysInMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate()
}

export function dayOfWeekUtc(year: number, month: number, day: number): number {
  return new Date(Date.UTC(year, month - 1, day)).getUTCDay() // 0 = Sun .. 6 = Sat
}

export function parseTimeMinutes(value?: string | null): number | null {
  if (!value) return null
  const m = value.trim().match(/^(\d{1,2}):(\d{2})$/)
  if (!m) return null
  const hour = Number(m[1])
  const min = Number(m[2])
  if (hour < 0 || hour > 23 || min < 0 || min > 59) return null
  return hour * 60 + min
}

export function formatMinutesToHHmm(totalMinutes: number): string {
  const safe = Math.max(0, Math.round(totalMinutes))
  const h = Math.floor(safe / 60)
  const m = safe % 60
  return `${h}:${pad2(m)}`
}

export function formatTimeClock(minutes: number): string {
  const safe = Math.max(0, Math.round(minutes)) % (24 * 60)
  const h = Math.floor(safe / 60)
  const m = safe % 60
  return `${pad2(h)}:${pad2(m)}`
}

export function formatSignedMinutes(minutes: number): string {
  const rounded = Math.round(minutes)
  if (rounded === 0) return '0:00'
  const sign = rounded > 0 ? '+' : '-'
  const abs = Math.abs(rounded)
  return `${sign}${Math.floor(abs / 60)}:${pad2(abs % 60)}`
}

export function fractionOfDayFromMinutes(minutes: number): number {
  return (minutes * 60) / 86_400
}

export function rawTotalDayMinutes(record: Pick<DayRecord, 'entrada' | 'almocoInicio' | 'almocoFim' | 'saida'>): number | null {
  const entrada = parseTimeMinutes(record.entrada)
  const saida = parseTimeMinutes(record.saida)
  if (entrada == null || saida == null) return null
  const total = saida - entrada
  const almIni = parseTimeMinutes(record.almocoInicio)
  const almFim = parseTimeMinutes(record.almocoFim)
  const almoco = almIni != null && almFim != null ? almFim - almIni : 0
  return total - almoco
}

export function totalDayMinutes(record: Pick<DayRecord, 'entrada' | 'almocoInicio' | 'almocoFim' | 'saida'>): number | null {
  const raw = rawTotalDayMinutes(record)
  if (raw == null) return null
  return raw > MAX_DAILY_MINUTES ? MAX_DAILY_MINUTES : raw
}

export function exceedsDailyLimit(record: Pick<DayRecord, 'entrada' | 'almocoInicio' | 'almocoFim' | 'saida'>): boolean {
  const raw = rawTotalDayMinutes(record)
  return raw != null && raw > MAX_DAILY_MINUTES
}

export function expectedDailyMinutes(defaults: DefaultTimes): number {
  const calc = totalDayMinutes(defaults)
  return calc != null && calc > 0 ? calc : 8 * 60
}

export function effectiveAutoHoliday(
  record: Pick<DayRecord, 'ignoreAutoHoliday'> | undefined | null,
  autoHoliday: Holiday | undefined | null
): Holiday | null {
  if (record?.ignoreAutoHoliday) return null
  return autoHoliday ?? null
}

function inferredTypeFromObservation(
  record: Pick<DayRecord, 'type' | 'ignoreAutoHoliday' | 'observacao' | 'entrada' | 'saida'> | undefined | null
): DayType | null {
  if (!record || record.type !== 'NORMAL' || record.ignoreAutoHoliday) return null
  if (record.entrada || record.saida) return null
  const obs = (record.observacao ?? '').trim().toLowerCase()
  if (!obs) return null
  if (obs === 'atestado' || obs.startsWith('atestado ')) return 'ATESTADO'
  if (obs === 'feriado' || obs.startsWith('feriado ')) return 'FERIADO'
  if (obs === 'folga' || obs.startsWith('folga ')) return 'FOLGA'
  return null
}

export function effectiveDayType(
  record: Partial<Pick<DayRecord, 'type' | 'ignoreAutoHoliday' | 'observacao' | 'entrada' | 'saida'>> | undefined | null,
  autoHoliday: Holiday | undefined | null,
  isVacationDay: boolean
): DayType {
  const activeHoliday = effectiveAutoHoliday(
    record ? { ignoreAutoHoliday: Boolean(record.ignoreAutoHoliday) } : null,
    autoHoliday
  )
  if (record && record.type && record.type !== 'NORMAL') return record.type
  if (isVacationDay) return 'FERIAS'
  if (activeHoliday) return 'FERIADO'
  if (record && record.type) {
    const inferred = inferredTypeFromObservation({
      type: record.type,
      ignoreAutoHoliday: Boolean(record.ignoreAutoHoliday),
      observacao: record.observacao ?? '',
      entrada: record.entrada ?? null,
      saida: record.saida ?? null
    })
    if (inferred) return inferred
  }
  return 'NORMAL'
}

export function computeMonthSummary(
  month: MonthRecord,
  defaults: DefaultTimes,
  vacations: VacationPeriod[] = []
): MonthBalanceSummary {
  const totalDays = daysInMonth(month.year, month.month)
  const dailyTargetMinutes = expectedDailyMinutes(defaults)
  const autoHolidays = holidaysForMonth(month.year, month.month)
  const byDay = new Map<number, DayRecord>()
  for (const d of month.days) {
    byDay.set(d.day, d)
  }

  let requiredWorkdays = 0
  let holidaysCount = 0
  let excusedDaysCount = 0
  let workedDaysCount = 0
  let workedMonthMinutes = 0
  let positiveOvertimeMinutes = 0
  let negativeDeficitMinutes = 0
  let cappedDaysCount = 0

  for (let day = 1; day <= totalDays; day++) {
    const dow = dayOfWeekUtc(month.year, month.month, day)
    const isWeekend = dow === 0 || dow === 6
    const isoDate = toIsoDate(month.year, month.month, day)
    const record = byDay.get(day)
    const autoHoliday = autoHolidays.get(day)
    const isInVacation = vacations.some((v) => vacationPeriodContains(v, isoDate))

    const effType = effectiveDayType(record, autoHoliday, isInVacation)
    const isHoliday = effType === 'FERIADO'
    const isExcused = effType === 'FOLGA' || effType === 'ATESTADO' || effType === 'FERIAS'

    if (!isWeekend) {
      if (isHoliday) holidaysCount++
      else if (isExcused) excusedDaysCount++
      else requiredWorkdays++
    } else if (isHoliday) {
      holidaysCount++
    }

    const worked = record ? totalDayMinutes(record) : null
    if (worked != null && worked >= 0) {
      workedDaysCount++
      workedMonthMinutes += worked
      if (record && exceedsDailyLimit(record)) {
        cappedDaysCount++
      }

      const dayRequirement = isWeekend || isHoliday || isExcused ? 0 : dailyTargetMinutes
      const delta = worked - dayRequirement
      if (delta < 0) {
        negativeDeficitMinutes += Math.abs(delta)
      } else if (delta > 0) {
        positiveOvertimeMinutes += delta
      }
    }
  }

  const expectedMonthMinutes = dailyTargetMinutes * requiredWorkdays
  const overtimeBankDeltaMinutes = positiveOvertimeMinutes - negativeDeficitMinutes
  const monthGoalBalanceMinutes = workedMonthMinutes - expectedMonthMinutes

  return {
    year: month.year,
    month: month.month,
    dailyTargetMinutes,
    requiredWorkdays,
    holidaysCount,
    excusedDaysCount,
    workedDaysCount,
    expectedMonthMinutes,
    workedMonthMinutes,
    overtimeBankDeltaMinutes,
    positiveOvertimeMinutes,
    negativeDeficitMinutes,
    monthGoalBalanceMinutes,
    cappedDaysCount
  }
}

export function computeYearSummary(
  year: number,
  monthsByNumber: Map<number, MonthRecord> | Record<number, MonthRecord>,
  defaults: DefaultTimes,
  vacations: VacationPeriod[] = []
): YearOvertimeSummary {
  const summaries: MonthBalanceSummary[] = []
  for (let m = 1; m <= 12; m++) {
    const rec =
      monthsByNumber instanceof Map
        ? monthsByNumber.get(m)
        : monthsByNumber[m]
    summaries.push(
      computeMonthSummary(rec ?? { year, month: m, days: [] }, defaults, vacations)
    )
  }

  let totalWorkedMinutes = 0
  let totalExpectedMinutes = 0
  let totalBankBalanceMinutes = 0
  let totalPositiveOvertimeMinutes = 0
  let totalNegativeDeficitMinutes = 0

  for (const s of summaries) {
    totalWorkedMinutes += s.workedMonthMinutes
    totalExpectedMinutes += s.expectedMonthMinutes
    totalBankBalanceMinutes += s.overtimeBankDeltaMinutes
    totalPositiveOvertimeMinutes += s.positiveOvertimeMinutes
    totalNegativeDeficitMinutes += s.negativeDeficitMinutes
  }

  return {
    year,
    months: summaries,
    totalWorkedMinutes,
    totalExpectedMinutes,
    totalBankBalanceMinutes,
    totalPositiveOvertimeMinutes,
    totalNegativeDeficitMinutes
  }
}

/**
 * Serial de data do Excel para o 1º dia de (year, month) na época Windows (1899-12-30).
 */
export function excelSerial(year: number, month: number): number {
  const excelEpochUtc = Date.UTC(1899, 11, 30)
  const firstDayUtc = Date.UTC(year, month - 1, 1)
  return Math.round((firstDayUtc - excelEpochUtc) / 86_400_000)
}

function isoDateToUtcMs(isoDate: string): number {
  const [y, m, d] = isoDate.split('-').map(Number)
  return Date.UTC(y, m - 1, d)
}

function todayLocalIsoDate(): string {
  const now = new Date()
  return toIsoDate(now.getFullYear(), now.getMonth() + 1, now.getDate())
}

function buildFevMaiCycle(year: number): OvertimeCycleDefinition {
  return {
    id: `${year}-02`,
    label: `Fev–Mai/${year}`,
    shortLabel: 'Fev–Mai',
    startDate: `${year}-02-01`,
    endDate: `${year}-05-31`,
    nextResetDate: `${year}-06-01`,
    nextCycleLabel: `Jun–Set/${year}`,
    months: [
      { year, month: 2 },
      { year, month: 3 },
      { year, month: 4 },
      { year, month: 5 }
    ]
  }
}

function buildJunSetCycle(year: number): OvertimeCycleDefinition {
  return {
    id: `${year}-06`,
    label: `Jun–Set/${year}`,
    shortLabel: 'Jun–Set',
    startDate: `${year}-06-01`,
    endDate: `${year}-09-30`,
    nextResetDate: `${year}-10-01`,
    nextCycleLabel: `Out/${year}–Jan/${year + 1}`,
    months: [
      { year, month: 6 },
      { year, month: 7 },
      { year, month: 8 },
      { year, month: 9 }
    ]
  }
}

function buildOutJanCycle(startYear: number): OvertimeCycleDefinition {
  const endYear = startYear + 1
  return {
    id: `${startYear}-10`,
    label: `Out/${startYear}–Jan/${endYear}`,
    shortLabel: 'Out–Jan',
    startDate: `${startYear}-10-01`,
    endDate: `${endYear}-01-31`,
    nextResetDate: `${endYear}-02-01`,
    nextCycleLabel: `Fev–Mai/${endYear}`,
    months: [
      { year: startYear, month: 10 },
      { year: startYear, month: 11 },
      { year: startYear, month: 12 },
      { year: endYear, month: 1 }
    ]
  }
}

export function overtimeCycleForDate(year: number, month: number): OvertimeCycleDefinition {
  if (month >= 2 && month <= 5) return buildFevMaiCycle(year)
  if (month >= 6 && month <= 9) return buildJunSetCycle(year)
  if (month >= 10) return buildOutJanCycle(year)
  return buildOutJanCycle(year - 1)
}

export function overtimeCyclesForYear(year: number): OvertimeCycleDefinition[] {
  return [buildFevMaiCycle(year), buildJunSetCycle(year), buildOutJanCycle(year)]
}

export function cycleTagForMonth(month: number): { label: string; isStart: boolean; isEnd: boolean } {
  if (month >= 2 && month <= 5) {
    return { label: 'Fev–Mai', isStart: month === 2, isEnd: month === 5 }
  }
  if (month >= 6 && month <= 9) {
    return { label: 'Jun–Set', isStart: month === 6, isEnd: month === 9 }
  }
  return { label: 'Out–Jan', isStart: month === 10, isEnd: month === 1 }
}

export function computeOvertimeCycleSummary(
  cycle: OvertimeCycleDefinition,
  getMonthRecord: (year: number, month: number) => MonthRecord | undefined,
  defaults: DefaultTimes,
  vacations: VacationPeriod[] = [],
  referenceIsoDate: string = todayLocalIsoDate()
): OvertimeCycleSummary {
  const summaries = cycle.months.map(({ year, month }) => {
    const rec = getMonthRecord(year, month)
    return computeMonthSummary(rec ?? { year, month, days: [] }, defaults, vacations)
  })

  let totalWorkedMinutes = 0
  let totalExpectedMinutes = 0
  let totalBankBalanceMinutes = 0
  let totalPositiveOvertimeMinutes = 0
  let totalNegativeDeficitMinutes = 0

  for (const s of summaries) {
    totalWorkedMinutes += s.workedMonthMinutes
    totalExpectedMinutes += s.expectedMonthMinutes
    totalBankBalanceMinutes += s.overtimeBankDeltaMinutes
    totalPositiveOvertimeMinutes += s.positiveOvertimeMinutes
    totalNegativeDeficitMinutes += s.negativeDeficitMinutes
  }

  const startMs = isoDateToUtcMs(cycle.startDate)
  const endMs = isoDateToUtcMs(cycle.endDate)
  const refMs = isoDateToUtcMs(referenceIsoDate)
  const dayMs = 86_400_000

  const totalCalendarDays = Math.max(1, Math.round((endMs - startMs) / dayMs) + 1)

  let status: OvertimeCycleStatus = 'ACTIVE'
  let elapsedCalendarDays = 0
  let daysRemaining = 0

  if (referenceIsoDate > cycle.endDate) {
    status = 'CLOSED'
    elapsedCalendarDays = totalCalendarDays
    daysRemaining = 0
  } else if (referenceIsoDate < cycle.startDate) {
    status = 'UPCOMING'
    elapsedCalendarDays = 0
    daysRemaining = totalCalendarDays
  } else {
    status = 'ACTIVE'
    elapsedCalendarDays = Math.min(
      totalCalendarDays,
      Math.max(1, Math.round((refMs - startMs) / dayMs) + 1)
    )
    daysRemaining = Math.max(0, Math.round((endMs - refMs) / dayMs))
  }

  const progressPercent = Math.min(
    100,
    Math.max(0, Math.round((elapsedCalendarDays / totalCalendarDays) * 100))
  )

  return {
    cycle,
    status,
    months: summaries,
    totalWorkedMinutes,
    totalExpectedMinutes,
    totalBankBalanceMinutes,
    totalPositiveOvertimeMinutes,
    totalNegativeDeficitMinutes,
    totalCalendarDays,
    elapsedCalendarDays,
    daysRemaining,
    progressPercent,
    isClosingSoon: status === 'ACTIVE' && daysRemaining <= 15,
    isClosingDay: status === 'ACTIVE' && referenceIsoDate === cycle.endDate,
    isResetDay: status === 'ACTIVE' && referenceIsoDate === cycle.startDate
  }
}
