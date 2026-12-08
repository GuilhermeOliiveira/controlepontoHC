export type HolidayScope = 'NACIONAL' | 'ESTADUAL_SP' | 'MUNICIPAL_SP' | 'FACULTATIVO'

export const HolidayScopeLabels: Record<HolidayScope, string> = {
  NACIONAL: 'Nacional',
  ESTADUAL_SP: 'Estadual SP',
  MUNICIPAL_SP: 'Municipal SP',
  FACULTATIVO: 'Ponto Facultativo'
}

export interface Holiday {
  date: string // YYYY-MM-DD
  year: number
  month: number
  day: number
  name: string
  scope: HolidayScope
}

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

function makeDate(year: number, month: number, day: number): string {
  return `${year}-${pad2(month)}-${pad2(day)}`
}

function addDaysUtc(year: number, month: number, day: number, deltaDays: number): {
  date: string
  year: number
  month: number
  day: number
} {
  const dt = new Date(Date.UTC(year, month - 1, day + deltaDays))
  const y = dt.getUTCFullYear()
  const m = dt.getUTCMonth() + 1
  const d = dt.getUTCDate()
  return {
    date: makeDate(y, m, d),
    year: y,
    month: m,
    day: d
  }
}

export function easterSunday(year: number): { date: string; year: number; month: number; day: number } {
  const a = year % 19
  const b = Math.floor(year / 100)
  const c = year % 100
  const d = Math.floor(b / 4)
  const e = b % 4
  const f = Math.floor((b + 8) / 25)
  const g = Math.floor((b - f + 1) / 3)
  const h = (19 * a + b - d - g + 15) % 30
  const i = Math.floor(c / 4)
  const k = c % 4
  const l = (32 + 2 * e + 2 * i - h - k) % 7
  const m = Math.floor((a + 11 * h + 22 * l) / 451)
  const month = Math.floor((h + l - 7 * m + 114) / 31)
  const day = ((h + l - 7 * m + 114) % 31) + 1
  return { date: makeDate(year, month, day), year, month, day }
}

function buildHoliday(year: number, month: number, day: number, name: string, scope: HolidayScope): Holiday {
  return {
    date: makeDate(year, month, day),
    year,
    month,
    day,
    name,
    scope
  }
}

export function holidaysForYear(year: number): Holiday[] {
  const easter = easterSunday(year)
  const carnivalMon = addDaysUtc(easter.year, easter.month, easter.day, -48)
  const carnivalTue = addDaysUtc(easter.year, easter.month, easter.day, -47)
  const goodFriday = addDaysUtc(easter.year, easter.month, easter.day, -2)
  const corpusChristi = addDaysUtc(easter.year, easter.month, easter.day, 60)

  return [
    buildHoliday(year, 1, 1, 'Confraternização Universal', 'NACIONAL'),
    buildHoliday(year, 1, 25, 'Aniversário de São Paulo', 'MUNICIPAL_SP'),
    buildHoliday(carnivalMon.year, carnivalMon.month, carnivalMon.day, 'Carnaval (Segunda-feira)', 'FACULTATIVO'),
    buildHoliday(carnivalTue.year, carnivalTue.month, carnivalTue.day, 'Carnaval (Terça-feira)', 'FACULTATIVO'),
    buildHoliday(goodFriday.year, goodFriday.month, goodFriday.day, 'Sexta-Feira Santa', 'NACIONAL'),
    buildHoliday(year, 4, 21, 'Tiradentes', 'NACIONAL'),
    buildHoliday(year, 5, 1, 'Dia do Trabalho', 'NACIONAL'),
    buildHoliday(corpusChristi.year, corpusChristi.month, corpusChristi.day, 'Corpus Christi', 'MUNICIPAL_SP'),
    buildHoliday(year, 7, 9, 'Revolução Constitucionalista', 'ESTADUAL_SP'),
    buildHoliday(year, 9, 7, 'Independência do Brasil', 'NACIONAL'),
    buildHoliday(year, 10, 12, 'Nossa Senhora Aparecida', 'NACIONAL'),
    buildHoliday(year, 11, 2, 'Finados', 'NACIONAL'),
    buildHoliday(year, 11, 15, 'Proclamação da República', 'NACIONAL'),
    buildHoliday(year, 11, 20, 'Dia da Consciência Negra', 'NACIONAL'),
    buildHoliday(year, 12, 25, 'Natal', 'NACIONAL')
  ].sort((a, b) => a.date.localeCompare(b.date))
}

export function holidaysForMonth(year: number, month: number): Map<number, Holiday> {
  const map = new Map<number, Holiday>()
  for (const h of holidaysForYear(year)) {
    if (h.month === month) {
      map.set(h.day, h)
    }
  }
  return map
}

export function holidayOn(dateStr: string): Holiday | undefined {
  const year = Number(dateStr.slice(0, 4))
  if (!Number.isFinite(year)) return undefined
  return holidaysForYear(year).find((h) => h.date === dateStr)
}
