import { strFromU8, unzipSync } from 'fflate'
import { holidaysForMonth } from './holidays'
import type { DayRecord, DayType } from './models'
import { daysInMonth, pad2, parseTimeMinutes } from './timeUtils'

export interface XlsxImportedMonth {
  year: number
  month: number
  sheetName: string
  days: DayRecord[]
}

export interface XlsxImportPreview {
  fileName: string
  months: XlsxImportedMonth[]
  totalDaysCount: number
  workedDaysCount: number
  excusedOrHolidayCount: number
}

interface RawCell {
  type: string
  v: string | null
  inlineText: string | null
}

const PT_MONTHS: Record<string, number> = {
  jan: 1,
  janeiro: 1,
  fev: 2,
  fevereiro: 2,
  mar: 3,
  marco: 3,
  março: 3,
  abr: 4,
  abril: 4,
  mai: 5,
  maio: 5,
  jun: 6,
  junho: 6,
  jul: 7,
  julho: 7,
  ago: 8,
  agosto: 8,
  set: 9,
  setembro: 9,
  out: 10,
  outubro: 10,
  nov: 11,
  novembro: 11,
  dez: 12,
  dezembro: 12
}

export function isZipBytes(bytes: Uint8Array): boolean {
  return (
    bytes.length >= 4 &&
    bytes[0] === 0x50 &&
    bytes[1] === 0x4b &&
    bytes[2] === 0x03 &&
    bytes[3] === 0x04
  )
}

function unescapeXml(text: string): string {
  return text
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&amp;/g, '&')
}

function parseSharedStrings(xml: string): string[] {
  const result: string[] = []
  const siRegex = /<si\b[^>]*>([\s\S]*?)<\/si>/g
  const tRegex = /<t\b[^>]*>([\s\S]*?)<\/t>/g
  let siMatch: RegExpExecArray | null
  while ((siMatch = siRegex.exec(xml)) !== null) {
    const body = siMatch[1]
    let combined = ''
    tRegex.lastIndex = 0
    let tMatch: RegExpExecArray | null
    while ((tMatch = tRegex.exec(body)) !== null) {
      combined += unescapeXml(tMatch[1])
    }
    result.push(combined)
  }
  return result
}

function parseWorkbookSheetNames(files: Record<string, Uint8Array>): Map<string, string> {
  const pathToName = new Map<string, string>()
  const wbBytes = files['xl/workbook.xml']
  if (!wbBytes) return pathToName

  const wbXml = strFromU8(wbBytes)
  const relBytes = files['xl/_rels/workbook.xml.rels']
  const ridToTarget = new Map<string, string>()

  if (relBytes) {
    const relXml = strFromU8(relBytes)
    const relRegex = /<Relationship\b([^>]*)\/?>/g
    let relMatch: RegExpExecArray | null
    while ((relMatch = relRegex.exec(relXml)) !== null) {
      const attrs = relMatch[1]
      const idM = attrs.match(/\bId="([^"]+)"/)
      const targetM = attrs.match(/\bTarget="([^"]+)"/)
      if (idM && targetM) {
        const rawTarget = targetM[1].replace(/^\/+/, '')
        const normalized = rawTarget.startsWith('xl/') ? rawTarget : `xl/${rawTarget}`
        ridToTarget.set(idM[1], normalized)
      }
    }
  }

  const sheetRegex = /<sheet\b([^>]*)\/?>/g
  let sheetMatch: RegExpExecArray | null
  let seq = 1
  while ((sheetMatch = sheetRegex.exec(wbXml)) !== null) {
    const attrs = sheetMatch[1]
    const nameM = attrs.match(/\bname="([^"]+)"/)
    const ridM = attrs.match(/\br:id="([^"]+)"/)
    const sheetName = nameM ? unescapeXml(nameM[1]) : `Planilha ${seq}`
    const target = (ridM && ridToTarget.get(ridM[1])) || `xl/worksheets/sheet${seq}.xml`
    pathToName.set(target, sheetName)
    seq++
  }
  return pathToName
}

function parseSheetCells(xml: string): Map<string, RawCell> {
  const cells = new Map<string, RawCell>()
  const cellRegex = /<c\b([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/g
  let m: RegExpExecArray | null
  while ((m = cellRegex.exec(xml)) !== null) {
    const attrs = m[1]
    const body = m[2] ?? ''
    const refMatch = attrs.match(/\br="([A-Z]+\d+)"/)
    if (!refMatch) continue
    const ref = refMatch[1]
    const typeMatch = attrs.match(/\bt="([^"]+)"/)
    const type = typeMatch ? typeMatch[1] : ''
    const vMatch = body.match(/<v>([\s\S]*?)<\/v>/)
    const v = vMatch ? unescapeXml(vMatch[1]) : null

    let inlineText: string | null = null
    if (body.includes('<is')) {
      const tRegex = /<t\b[^>]*>([\s\S]*?)<\/t>/g
      let combined = ''
      let tm: RegExpExecArray | null
      while ((tm = tRegex.exec(body)) !== null) {
        combined += unescapeXml(tm[1])
      }
      inlineText = combined
    }

    cells.set(ref, { type, v, inlineText })
  }
  return cells
}

function cellText(cell: RawCell | undefined, sharedStrings: string[]): string {
  if (!cell) return ''
  if (cell.type === 's') {
    const idx = Number(cell.v)
    return Number.isInteger(idx) && idx >= 0 && idx < sharedStrings.length ? sharedStrings[idx] : ''
  }
  if (cell.type === 'inlineStr') {
    return cell.inlineText ?? cell.v ?? ''
  }
  if (cell.type === 'str') {
    return cell.v ?? cell.inlineText ?? ''
  }
  return cell.v ?? cell.inlineText ?? ''
}

function excelSerialToYearMonth(serial: number): { year: number; month: number } | null {
  if (!Number.isFinite(serial) || serial < 20_000 || serial > 90_000) return null
  const epochUtc = Date.UTC(1899, 11, 30)
  const dt = new Date(epochUtc + Math.round(serial) * 86_400_000)
  return {
    year: dt.getUTCFullYear(),
    month: dt.getUTCMonth() + 1
  }
}

function parseReferenceYearMonth(
  d6Cell: RawCell | undefined,
  sharedStrings: string[]
): { year: number; month: number } | null {
  if (!d6Cell) return null
  const text = cellText(d6Cell, sharedStrings).trim()
  if (!text) return null

  if (d6Cell.type !== 's' && d6Cell.type !== 'str' && d6Cell.type !== 'inlineStr') {
    const serial = Number(text)
    const fromSerial = excelSerialToYearMonth(serial)
    if (fromSerial) return fromSerial
  }

  let m = text.match(/^(\d{4})[-/](\d{1,2})(?:[-/]\d{1,2})?$/)
  if (m) {
    const year = Number(m[1])
    const month = Number(m[2])
    if (month >= 1 && month <= 12) return { year, month }
  }

  m = text.match(/^(?:\d{1,2}\/)?(\d{1,2})\/(\d{4})$/)
  if (m) {
    const month = Number(m[1])
    const year = Number(m[2])
    if (month >= 1 && month <= 12) return { year, month }
  }

  m = text.match(/^([a-zA-ZçÇ]+)\s*[/\- ]\s*(\d{2,4})$/)
  if (m) {
    const month = PT_MONTHS[m[1].toLowerCase()]
    let year = Number(m[2])
    if (year < 100) year += 2000
    if (month && year >= 2000) return { year, month }
  }

  const serialFallback = Number(text)
  return excelSerialToYearMonth(serialFallback)
}

function parseCellTime(cell: RawCell | undefined, sharedStrings: string[]): string | null {
  if (!cell) return null
  const text = cellText(cell, sharedStrings).trim()
  if (!text) return null

  if (cell.type === 's' || cell.type === 'str' || cell.type === 'inlineStr') {
    const hm = text.match(/^(\d{1,2}):(\d{2})(?::\d{2})?$/)
    if (hm) {
      const normalized = `${pad2(Number(hm[1]))}:${hm[2]}`
      return parseTimeMinutes(normalized) != null ? normalized : null
    }
    return null
  }

  const num = Number(text)
  if (!Number.isFinite(num) || num <= 0) return null
  const frac = num >= 1 ? num % 1 : num
  if (frac <= 0) return null
  const totalMinutes = Math.round(frac * 1440) % 1440
  const hh = Math.floor(totalMinutes / 60)
  const mm = totalMinutes % 60
  return `${pad2(hh)}:${pad2(mm)}`
}

function inferDayType(
  day: number,
  year: number,
  month: number,
  entrada: string | null,
  saida: string | null,
  observacao: string,
  autoHolidayDays: Set<number>
): DayType {
  if (entrada != null || saida != null) return 'NORMAL'
  const lower = observacao.trim().toLowerCase()
  if (!lower) return 'NORMAL'
  if (lower.startsWith('atestado')) return 'ATESTADO'
  if (lower.startsWith('férias') || lower.startsWith('ferias')) return 'FERIAS'
  if (lower.startsWith('folga')) return 'FOLGA'
  if (lower.startsWith('feriado') || autoHolidayDays.has(day)) {
    return 'FERIADO'
  }
  void year
  void month
  return 'NORMAL'
}

export function parseHoursXlsx(
  bytes: Uint8Array,
  fileName: string,
  fallbackYear?: number,
  fallbackMonth?: number
): XlsxImportPreview {
  if (!isZipBytes(bytes)) {
    throw new Error('O arquivo selecionado não é uma planilha .xlsx válida.')
  }

  let files: Record<string, Uint8Array>
  try {
    files = unzipSync(bytes)
  } catch {
    throw new Error('Não foi possível abrir o arquivo .xlsx.')
  }

  const sharedStrings = files['xl/sharedStrings.xml']
    ? parseSharedStrings(strFromU8(files['xl/sharedStrings.xml']))
    : []

  const sheetNamesMap = parseWorkbookSheetNames(files)
  const sheetPaths = Object.keys(files)
    .filter((p) => /^xl\/worksheets\/sheet\d+\.xml$/i.test(p))
    .sort((a, b) => {
      const na = Number(a.match(/sheet(\d+)\.xml/i)?.[1] ?? 0)
      const nb = Number(b.match(/sheet(\d+)\.xml/i)?.[1] ?? 0)
      return na - nb
    })

  if (sheetPaths.length === 0) {
    throw new Error('Nenhuma aba de planilha encontrada no arquivo .xlsx.')
  }

  const importedMonths: XlsxImportedMonth[] = []

  for (const path of sheetPaths) {
    const xml = strFromU8(files[path])
    const cells = parseSheetCells(xml)
    const sheetName = sheetNamesMap.get(path) ?? 'Planilha'

    const hasExpectedHeader =
      cellText(cells.get('A8'), sharedStrings).trim().toLowerCase() === 'dia' &&
      cellText(cells.get('B8'), sharedStrings).trim().toLowerCase().includes('entrada')

    let refYm = parseReferenceYearMonth(cells.get('D6'), sharedStrings)
    if (!refYm && hasExpectedHeader && fallbackYear && fallbackMonth) {
      refYm = { year: fallbackYear, month: fallbackMonth }
    }
    if (!refYm) continue

    const { year, month } = refYm
    const maxDay = daysInMonth(year, month)
    const autoHolidayDays = new Set<number>(holidaysForMonth(year, month).keys())

    const daysByNum = new Map<number, DayRecord>()

    for (const [ref, cell] of cells.entries()) {
      const colMatch = ref.match(/^A(\d+)$/)
      if (!colMatch) continue
      const row = Number(colMatch[1])
      if (row < 9) continue

      const dayNum = Math.round(Number(cellText(cell, sharedStrings).trim()))
      if (!Number.isInteger(dayNum) || dayNum < 1 || dayNum > maxDay) continue

      const entrada = parseCellTime(cells.get(`B${row}`), sharedStrings)
      const almocoInicio = parseCellTime(cells.get(`C${row}`), sharedStrings)
      const almocoFim = parseCellTime(cells.get(`D${row}`), sharedStrings)
      const saida = parseCellTime(cells.get(`E${row}`), sharedStrings)
      const observacao = cellText(cells.get(`G${row}`), sharedStrings).trim()
      const type = inferDayType(dayNum, year, month, entrada, saida, observacao, autoHolidayDays)

      const hasContent =
        entrada != null ||
        almocoInicio != null ||
        almocoFim != null ||
        saida != null ||
        observacao.length > 0 ||
        type !== 'NORMAL'

      if (hasContent) {
        daysByNum.set(dayNum, {
          day: dayNum,
          entrada,
          almocoInicio,
          almocoFim,
          saida,
          observacao,
          type
        })
      }
    }

    const days = Array.from(daysByNum.values()).sort((a, b) => a.day - b.day)
    if (days.length > 0 || hasExpectedHeader) {
      importedMonths.push({ year, month, sheetName, days })
    }
  }

  if (importedMonths.length === 0) {
    throw new Error(
      'Formato não reconhecido. Selecione uma planilha no modelo "Planilha de Horas" (.xlsx) ou um relatório de catraca (.csv).'
    )
  }

  let totalDaysCount = 0
  let workedDaysCount = 0
  let excusedOrHolidayCount = 0
  for (const m of importedMonths) {
    totalDaysCount += m.days.length
    for (const d of m.days) {
      if (d.entrada || d.saida) workedDaysCount++
      if (d.type !== 'NORMAL') excusedOrHolidayCount++
    }
  }

  return {
    fileName,
    months: importedMonths,
    totalDaysCount,
    workedDaysCount,
    excusedOrHolidayCount
  }
}
