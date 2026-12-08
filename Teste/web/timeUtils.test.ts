import { describe, expect, it } from 'vitest'
import {
  ALL_DAY_TYPES,
  CloudDayTypeCodec,
  DEFAULT_TIMES,
  countVisiblePending
} from '../../web/src/lib/models'
import {
  computeMonthSummary,
  computeYearSummary,
  excelSerial,
  exceedsDailyLimit,
  totalDayMinutes
} from '../../web/src/lib/timeUtils'

describe('timeUtils', () => {
  it('matches Android excelSerial dates', () => {
    expect(excelSerial(2026, 11)).toBe(46327)
    expect(excelSerial(2026, 12)).toBe(46357)
  })

  it('caps worked hours at 10 hours daily', () => {
    const rec = {
      day: 1,
      entrada: '07:00',
      almocoInicio: '12:00',
      almocoFim: '13:00',
      saida: '19:00',
      observacao: '',
      type: 'NORMAL' as const
    }
    expect(totalDayMinutes(rec)).toBe(600)
    expect(exceedsDailyLimit(rec)).toBe(true)
  })

  it('computes monthly summary subtracting holidays, vacations and early departures', () => {
    const summary = computeMonthSummary(
      {
        year: 2026,
        month: 7,
        days: [
          { day: 1, entrada: '08:00', almocoInicio: '12:00', almocoFim: '13:00', saida: '18:00', observacao: '', type: 'NORMAL' },
          { day: 2, entrada: '08:00', almocoInicio: '12:00', almocoFim: '13:00', saida: '15:30', observacao: '', type: 'NORMAL' },
          { day: 4, entrada: '09:00', almocoInicio: null, almocoFim: null, saida: '11:00', observacao: '', type: 'NORMAL' },
          { day: 6, entrada: null, almocoInicio: null, almocoFim: null, saida: null, observacao: 'Atestado', type: 'ATESTADO' }
        ]
      },
      DEFAULT_TIMES,
      [{ id: 'v1', startDate: '2026-07-20', endDate: '2026-07-24', sellDays: 0, status: 'PLANEJADA', notes: '' }]
    )

    expect(summary.requiredWorkdays).toBe(16)
    expect(summary.holidaysCount).toBe(1)
    expect(summary.excusedDaysCount).toBe(6)
    expect(summary.expectedMonthMinutes).toBe(128 * 60)
    expect(summary.workedMonthMinutes).toBe(17 * 60 + 30)
    expect(summary.positiveOvertimeMinutes).toBe(180)
    expect(summary.negativeDeficitMinutes).toBe(90)
    expect(summary.overtimeBankDeltaMinutes).toBe(90)
  })

  it('supports ignoreAutoHoliday override and CloudDayTypeCodec', () => {
    const overrideSummary = computeMonthSummary(
      {
        year: 2026,
        month: 7,
        days: [
          {
            day: 9,
            entrada: '08:00',
            almocoInicio: '11:00',
            almocoFim: '12:00',
            saida: '17:00',
            observacao: '',
            type: 'NORMAL',
            ignoreAutoHoliday: true
          }
        ]
      },
      DEFAULT_TIMES
    )
    expect(overrideSummary.requiredWorkdays).toBe(23)
    expect(overrideSummary.holidaysCount).toBe(0)

    expect(CloudDayTypeCodec.encode('NORMAL', true)).toBe('NORMAL_NO_HOLIDAY')
    expect(CloudDayTypeCodec.decode('NORMAL_NO_HOLIDAY')).toEqual({
      type: 'NORMAL',
      ignoreAutoHoliday: true
    })
    for (const t of ALL_DAY_TYPES) {
      expect(CloudDayTypeCodec.decode(CloudDayTypeCodec.encode(t, false))).toEqual({
        type: t,
        ignoreAutoHoliday: false
      })
    }

    expect(
      countVisiblePending(
        { pendingMonths: ['2026-12'], pendingVacations: true, pendingDefaults: true },
        new Set(['month:2026-12', 'vacations', 'defaults'])
      )
    ).toBe(0)

    const yearSummary = computeYearSummary(
      2026,
      new Map([[1, { year: 2026, month: 1, days: [] }]]),
      DEFAULT_TIMES
    )
    expect(yearSummary.months.length).toBe(12)
  })

  it('reduces monthly target when days have Atestado, Feriado or Folga observation presets', () => {
    const baseSummary = computeMonthSummary({ year: 2026, month: 11, days: [] }, DEFAULT_TIMES)
    const withObsSummary = computeMonthSummary(
      {
        year: 2026,
        month: 11,
        days: [
          { day: 3, entrada: null, almocoInicio: null, almocoFim: null, saida: null, observacao: 'Atestado', type: 'NORMAL' },
          { day: 4, entrada: null, almocoInicio: null, almocoFim: null, saida: null, observacao: 'Feriado', type: 'NORMAL' },
          { day: 5, entrada: null, almocoInicio: null, almocoFim: null, saida: null, observacao: 'Folga', type: 'NORMAL' }
        ]
      },
      DEFAULT_TIMES
    )

    expect(withObsSummary.requiredWorkdays).toBe(baseSummary.requiredWorkdays - 3)
    expect(withObsSummary.expectedMonthMinutes).toBe(baseSummary.expectedMonthMinutes - 3 * 8 * 60)
    expect(withObsSummary.excusedDaysCount).toBe(baseSummary.excusedDaysCount + 2)
    expect(withObsSummary.holidaysCount).toBe(baseSummary.holidaysCount + 1)
  })
})
