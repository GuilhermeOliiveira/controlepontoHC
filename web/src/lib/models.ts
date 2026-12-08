export type DayType = 'NORMAL' | 'FERIADO' | 'FOLGA' | 'ATESTADO' | 'FERIAS'

export const ALL_DAY_TYPES: DayType[] = ['NORMAL', 'FERIADO', 'FOLGA', 'ATESTADO', 'FERIAS']

export const DayTypeLabels: Record<DayType, string> = {
  NORMAL: 'Dia normal',
  FERIADO: 'Feriado',
  FOLGA: 'Folga',
  ATESTADO: 'Atestado',
  FERIAS: 'Férias'
}

export interface DayRecord {
  day: number
  entrada: string | null
  almocoInicio: string | null
  almocoFim: string | null
  saida: string | null
  observacao: string
  type: DayType
  ignoreAutoHoliday?: boolean
}

export interface MonthRecord {
  year: number
  month: number
  days: DayRecord[]
}

export interface DefaultTimes {
  entrada: string
  almocoInicio: string
  almocoFim: string
  saida: string
}

export const DEFAULT_TIMES: DefaultTimes = {
  entrada: '08:00',
  almocoInicio: '11:00',
  almocoFim: '12:00',
  saida: '17:00'
}

export interface UserProfile {
  id: string
  fullName: string
  cpf: string
  email: string
  provider: string
}

export type VacationStatus = 'PLANEJADA' | 'APROVADA' | 'EM_ANDAMENTO' | 'CONCLUIDA'

export const ALL_VACATION_STATUSES: VacationStatus[] = [
  'PLANEJADA',
  'APROVADA',
  'EM_ANDAMENTO',
  'CONCLUIDA'
]

export const VacationStatusLabels: Record<VacationStatus, string> = {
  PLANEJADA: 'Planejada',
  APROVADA: 'Aprovada',
  EM_ANDAMENTO: 'Em andamento',
  CONCLUIDA: 'Concluída'
}

export interface VacationPeriod {
  id: string
  startDate: string // YYYY-MM-DD
  endDate: string // YYYY-MM-DD
  sellDays: number
  status: VacationStatus
  notes: string
}

export interface VacationConfig {
  annualAllowanceDays: number
  periods: VacationPeriod[]
}

export const DEFAULT_VACATION_CONFIG: VacationConfig = {
  annualAllowanceDays: 30,
  periods: []
}

export interface MonthBalanceSummary {
  year: number
  month: number
  dailyTargetMinutes: number
  requiredWorkdays: number
  holidaysCount: number
  excusedDaysCount: number
  workedDaysCount: number
  expectedMonthMinutes: number
  workedMonthMinutes: number
  overtimeBankDeltaMinutes: number
  positiveOvertimeMinutes: number
  negativeDeficitMinutes: number
  monthGoalBalanceMinutes: number
  cappedDaysCount: number
}

export interface YearOvertimeSummary {
  year: number
  months: MonthBalanceSummary[]
  totalWorkedMinutes: number
  totalExpectedMinutes: number
  totalBankBalanceMinutes: number
  totalPositiveOvertimeMinutes: number
  totalNegativeDeficitMinutes: number
}

export type OvertimeCycleStatus = 'CLOSED' | 'ACTIVE' | 'UPCOMING'

export interface OvertimeCycleMonthRef {
  year: number
  month: number
}

export interface OvertimeCycleDefinition {
  id: string
  label: string
  shortLabel: string
  startDate: string // YYYY-MM-DD
  endDate: string // YYYY-MM-DD
  nextResetDate: string // YYYY-MM-DD
  nextCycleLabel: string
  months: OvertimeCycleMonthRef[]
}

export interface OvertimeCycleSummary {
  cycle: OvertimeCycleDefinition
  status: OvertimeCycleStatus
  months: MonthBalanceSummary[]
  totalWorkedMinutes: number
  totalExpectedMinutes: number
  totalBankBalanceMinutes: number
  totalPositiveOvertimeMinutes: number
  totalNegativeDeficitMinutes: number
  totalCalendarDays: number
  elapsedCalendarDays: number
  daysRemaining: number
  progressPercent: number
  isClosingSoon: boolean
  isClosingDay: boolean
  isResetDay: boolean
}

export interface PendingSyncQueue {
  pendingMonths: string[]
  pendingVacations: boolean
  pendingDefaults: boolean
}

export const CloudDayTypeCodec = {
  NORMAL_NO_HOLIDAY: 'NORMAL_NO_HOLIDAY',
  encode(type: DayType, ignoreAutoHoliday = false): string {
    return type === 'NORMAL' && ignoreAutoHoliday ? 'NORMAL_NO_HOLIDAY' : type
  },
  decode(raw: string): { type: DayType; ignoreAutoHoliday: boolean } {
    if (raw === 'NORMAL_NO_HOLIDAY') {
      return { type: 'NORMAL', ignoreAutoHoliday: true }
    }
    if (ALL_DAY_TYPES.includes(raw as DayType)) {
      return { type: raw as DayType, ignoreAutoHoliday: false }
    }
    return { type: 'NORMAL', ignoreAutoHoliday: false }
  }
}

export function userInitials(profile: Pick<UserProfile, 'fullName' | 'email'>): string {
  const parts = profile.fullName.trim().split(/\s+/).filter(Boolean)
  if (parts.length >= 2) {
    return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
  }
  if (parts.length === 1) {
    return parts[0].slice(0, 2).toUpperCase()
  }
  if (profile.email.trim()) {
    return profile.email.trim().slice(0, 2).toUpperCase()
  }
  return 'HC'
}

export function vacationTotalCalendarDays(period: Pick<VacationPeriod, 'startDate' | 'endDate'>): number {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(period.startDate) || !/^\d{4}-\d{2}-\d{2}$/.test(period.endDate)) {
    return 0
  }
  const [sy, sm, sd] = period.startDate.split('-').map(Number)
  const [ey, em, ed] = period.endDate.split('-').map(Number)
  const startUtc = Date.UTC(sy, sm - 1, sd)
  const endUtc = Date.UTC(ey, em - 1, ed)
  if (endUtc < startUtc) return 0
  return Math.round((endUtc - startUtc) / 86_400_000) + 1
}

export function vacationTotalConsumedDays(period: VacationPeriod): number {
  return vacationTotalCalendarDays(period) + Math.max(0, period.sellDays || 0)
}

export function vacationPeriodContains(period: VacationPeriod, isoDate: string): boolean {
  if (!period.startDate || !period.endDate) return false
  return isoDate >= period.startDate && isoDate <= period.endDate
}

export function countVisiblePending(queue: PendingSyncQueue, inFlightKeys: Set<string>): number {
  const monthsCount = queue.pendingMonths.filter((m) => !inFlightKeys.has(`month:${m}`)).length
  const vacCount = queue.pendingVacations && !inFlightKeys.has('vacations') ? 1 : 0
  const defCount = queue.pendingDefaults && !inFlightKeys.has('defaults') ? 1 : 0
  return monthsCount + vacCount + defCount
}
