import fs from 'node:fs'
import path from 'node:path'
import { strFromU8, unzipSync } from 'fflate'
import { describe, expect, it } from 'vitest'
import { exportXlsxFromTemplate } from '../../web/src/lib/xlsxExporter'

describe('xlsxExporter', () => {
  it('preserves template, removes metadata, zeros vacations and respects holiday overrides', () => {
    const templatePath = path.resolve(__dirname, '../../web/public/planilha_template.xlsx')
    const templateBytes = new Uint8Array(fs.readFileSync(templatePath))

    const outBytes = exportXlsxFromTemplate(
      templateBytes,
      {
        year: 2026,
        month: 12,
        days: [
          {
            day: 1,
            entrada: '08:00',
            almocoInicio: '11:00',
            almocoFim: '12:00',
            saida: '17:00',
            observacao: '',
            type: 'NORMAL'
          },
          {
            day: 2,
            entrada: null,
            almocoInicio: null,
            almocoFim: null,
            saida: null,
            observacao: 'Atestado & teste',
            type: 'NORMAL'
          },
          {
            day: 10,
            entrada: '08:00',
            almocoInicio: '11:00',
            almocoFim: '12:00',
            saida: '17:00',
            observacao: '',
            type: 'NORMAL'
          },
          {
            day: 25,
            entrada: null,
            almocoInicio: null,
            almocoFim: null,
            saida: null,
            observacao: '',
            type: 'NORMAL',
            ignoreAutoHoliday: true
          }
        ]
      },
      [{ id: 'v1', startDate: '2026-12-10', endDate: '2026-12-11', sellDays: 0, status: 'PLANEJADA', notes: '' }]
    )

    const zipMap = unzipSync(outBytes)
    expect(zipMap['xl/metadata']).toBeUndefined()
    expect(zipMap['xl/media/image1.png']).toBeDefined()

    const sheetXml = strFromU8(zipMap['xl/worksheets/sheet1.xml'])
    const wbXml = strFromU8(zipMap['xl/workbook.xml'])
    const sharedXml = strFromU8(zipMap['xl/sharedStrings.xml'])

    expect(sheetXml).toContain('<c r="D6" s="5"><v>46357.0</v></c>')
    expect(sheetXml).toContain('<c r="B9" s="8"><v>0.3333')
    expect(sheetXml).not.toContain('t="inlineStr"')

    // Dia 10 em férias (linha 18): horas zeradas/vazias e total apenas do dia 1 (8h)
    expect(sheetXml).toContain('<c r="B18" s="8"/>')
    expect(sheetXml).toContain('<c r="F18" s="9"><f t="shared" si="1"/><v>0</v></c>')
    expect(sheetXml).toContain('<c r="F40" s="18"><f>SUM(F9:F39)</f><v>0.3333333333333333</v></c>')

    // Dia 25 (linha 33) removido manualmente via ignoreAutoHoliday -> G33 vazio
    expect(sheetXml).toContain('<c r="G33" s="10"/>')

    expect(wbXml).toContain('<calcPr fullCalcOnLoad="1"/>')
    expect(wbXml).not.toContain('GoogleSheetsCustomDataVersion2')
    expect(sharedXml).toContain('Atestado &amp; teste')
    expect(sharedXml).toContain('Férias')
  })

  it('writes employee name and formatted CPF into D4/D5 and clears D5 when CPF is empty', () => {
    const templatePath = path.resolve(__dirname, '../../web/public/planilha_template.xlsx')
    const templateBytes = new Uint8Array(fs.readFileSync(templatePath))
    const emptyMonth = { year: 2026, month: 12, days: [] }

    function resolveCell(outBytes: Uint8Array, ref: string): string | null {
      const zipMap = unzipSync(outBytes)
      const sheetXml = strFromU8(zipMap['xl/worksheets/sheet1.xml'])
      const sharedXml = strFromU8(zipMap['xl/sharedStrings.xml'])
      const strings = Array.from(sharedXml.matchAll(/<si\b[^>]*>([\s\S]*?)<\/si>/g)).map((m) =>
        Array.from(m[1].matchAll(/<t\b[^>]*>([\s\S]*?)<\/t>/g))
          .map((tm) => tm[1])
          .join('')
      )
      const cell = new RegExp(`<c r="${ref}"([^>]*)(?:/>|>([\\s\\S]*?)</c>)`).exec(sheetXml)
      if (!cell || !cell[1].includes('t="s"')) return null
      const idx = /<v>(\d+)<\/v>/.exec(cell[2] || '')
      return idx ? strings[Number(idx[1])] : null
    }

    const withCpf = exportXlsxFromTemplate(
      templateBytes,
      emptyMonth,
      [],
      'Guilherme Oliveira',
      '12345678901'
    )
    expect(resolveCell(withCpf, 'D4')).toBe('Guilherme Oliveira')
    expect(resolveCell(withCpf, 'D5')).toBe('123.456.789-01')

    const withoutCpf = exportXlsxFromTemplate(templateBytes, emptyMonth, [], 'Maria Silva', '')
    expect(resolveCell(withoutCpf, 'D4')).toBe('Maria Silva')
    expect(resolveCell(withoutCpf, 'D5')).toBeNull()
  })
})
