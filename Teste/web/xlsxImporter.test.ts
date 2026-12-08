import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import { isZipBytes, parseHoursXlsx } from '../../web/src/lib/xlsxImporter'

describe('xlsxImporter', () => {
  it('identifies xlsx zip signature vs csv bytes', () => {
    const csvBytes = new TextEncoder().encode('Data;Hora;CPF\n01/11/2026;08:00;123')
    expect(isZipBytes(csvBytes)).toBe(false)

    const xlsxBytes = new Uint8Array(
      readFileSync(resolve(__dirname, '../../Planilha de Horas 11.xlsx'))
    )
    expect(isZipBytes(xlsxBytes)).toBe(true)
  })

  it('imports Planilha de Horas 11.xlsx regardless of custom file name', () => {
    const xlsxBytes = new Uint8Array(
      readFileSync(resolve(__dirname, '../../Planilha de Horas 11.xlsx'))
    )
    const preview = parseHoursXlsx(xlsxBytes, 'Relatorio_Personalizado_Outro_Nome.xlsx')

    expect(preview.months).toHaveLength(1)
    const nov = preview.months[0]
    expect(nov.year).toBe(2026)
    expect(nov.month).toBe(11)

    const day2 = nov.days.find((d) => d.day === 2)
    expect(day2).toMatchObject({
      day: 2,
      entrada: '07:32',
      almocoInicio: '11:00',
      almocoFim: '12:00',
      saida: '16:00',
      type: 'NORMAL'
    })

    const day3 = nov.days.find((d) => d.day === 3)
    expect(day3).toMatchObject({
      day: 3,
      entrada: null,
      saida: null,
      observacao: 'Atestado',
      type: 'ATESTADO'
    })

    const day4 = nov.days.find((d) => d.day === 4)
    expect(day4?.type).toBe('ATESTADO')

    const day20 = nov.days.find((d) => d.day === 20)
    expect(day20).toMatchObject({
      day: 20,
      type: 'FERIADO',
      observacao: 'Dia Nacional de Zumbi e da Consciência Negra'
    })
  })
})
