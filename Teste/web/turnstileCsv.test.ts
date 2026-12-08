import { describe, expect, it } from 'vitest'
import { parseTurnstileCsv } from '../../web/src/lib/turnstileCsv'

function encodeUtf16Le(text: string, withBom = false): Uint8Array {
  const buf = new Uint8Array(text.length * 2 + (withBom ? 2 : 0))
  let offset = 0
  if (withBom) {
    buf[0] = 0xff
    buf[1] = 0xfe
    offset = 2
  }
  for (let i = 0; i < text.length; i++) {
    const code = text.charCodeAt(i)
    buf[offset + i * 2] = code & 0xff
    buf[offset + i * 2 + 1] = (code >> 8) & 0xff
  }
  return buf
}

describe('turnstileCsv', () => {
  it('parses UTF-16LE without BOM and picks first entry + last exit per day', () => {
    const csv = [
      'NOME;RELOGIO_CATRACA;CODIGO_DO_CRACHA;DIRECAO;ID_COLAB;CPF;DATA_HORA;BLOQUEIO;AREA;TERMINAL;CD_EMPRESA',
      'COLABORADOR TESTE;CATRACA;1001;SAIDA;10;="11122233344";01/10/2026 9:15:10;CATRACA 1;AREA 1;;',
      'COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";01/10/2026 7:14:01;CATRACA 1;AREA 1;;',
      'COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";01/10/2026 9:22:00;CATRACA 1;AREA 1;;',
      'COLABORADOR TESTE;CATRACA;1001;SAIDA;10;="11122233344";01/10/2026 16:48:59;CATRACA 1;AREA 1;;',
      'COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";05/11/2026 08:02:11;CATRACA 1;AREA 1;;',
      'COLABORADOR TESTE;CATRACA;1001;SAIDA;10;="11122233344";05/11/2026 17:10:00;CATRACA 1;AREA 1;;',
      'COLABORADOR TESTE;CATRACA;1001;ENTRADA;10;="11122233344";08/12/2026 7:55:00;CATRACA 1;AREA 1;;'
    ].join('\r\n')

    const preview = parseTurnstileCsv(encodeUtf16Le(csv, false), 'relatorio.csv')
    expect(preview.totalEventsRead).toBe(7)
    expect(preview.affectedMonths).toEqual(['2026-10', '2026-11', '2026-12'])
    expect(preview.days.length).toBe(3)
    expect(preview.days[0].firstEntry).toBe('07:14')
    expect(preview.days[0].lastExit).toBe('16:48')
    expect(preview.days[1].firstEntry).toBe('08:02')
    expect(preview.days[1].lastExit).toBe('17:10')
    expect(preview.days[2].firstEntry).toBe('07:55')
    expect(preview.days[2].lastExit).toBeNull()
  })

  it('filters by user CPF when multiple employees exist in CSV', () => {
    const csv = [
      'NOME;DIRECAO;CPF;DATA_HORA',
      'OUTRA PESSOA;ENTRADA;="99988877766";02/10/2026 09:00:00',
      'OUTRA PESSOA;SAIDA;="99988877766";02/10/2026 18:00:00',
      'JOAO TESTE;ENTRADA;="11122233344";02/10/2026 07:30:00',
      'JOAO TESTE;SAIDA;="11122233344";02/10/2026 16:30:00'
    ].join('\n')

    const preview = parseTurnstileCsv(encodeUtf16Le(csv, true), 'multi.csv', '111.222.333-44')
    expect(preview.filteredByCpf).toBe(true)
    expect(preview.totalEventsRead).toBe(2)
    expect(preview.days[0].firstEntry).toBe('07:30')
    expect(preview.days[0].lastExit).toBe('16:30')
  })
})
