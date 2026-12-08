import { describe, expect, it } from 'vitest'
import { easterSunday, holidayOn, holidaysForMonth } from '../../web/src/lib/holidays'

describe('holidays BR/SP', () => {
  it('computes Easter Sunday accurately', () => {
    expect(easterSunday(2026).date).toBe('2026-04-05')
    expect(easterSunday(2027).date).toBe('2027-03-28')
  })

  it('includes national, state SP, municipal SP and movable holidays', () => {
    expect(holidayOn('2026-01-25')?.scope).toBe('MUNICIPAL_SP')
    expect(holidayOn('2026-07-09')?.scope).toBe('ESTADUAL_SP')
    expect(holidayOn('2026-11-20')?.scope).toBe('NACIONAL')
    expect(holidayOn('2026-04-03')?.name).toBe('Sexta-Feira Santa')
    expect(holidayOn('2026-06-04')?.name).toBe('Corpus Christi')
    expect(holidayOn('2026-08-12')).toBeUndefined()
  })

  it('returns expected month holiday map', () => {
    const nov2026 = holidaysForMonth(2026, 11)
    expect(Array.from(nov2026.keys()).sort((a, b) => a - b)).toEqual([2, 15, 20])
  })
})
