import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate'
import { formatCpf } from './cpfUtils'
import { holidaysForMonth } from './holidays'
import { vacationPeriodContains, type DayRecord, type MonthRecord, type VacationPeriod } from './models'
import {
  daysInMonth,
  effectiveAutoHoliday,
  excelSerial,
  fractionOfDayFromMinutes,
  parseTimeMinutes,
  toIsoDate,
  totalDayMinutes
} from './timeUtils'

function escapeXmlText(text: string): string {
  let out = ''
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    const code = text.charCodeAt(i)
    if (code < 0x20 && code !== 0x9 && code !== 0xa && code !== 0xd) continue
    if (ch === '&') out += '&amp;'
    else if (ch === '<') out += '&lt;'
    else if (ch === '>') out += '&gt;'
    else if (ch === '"') out += '&quot;'
    else if (ch === "'") out += '&apos;'
    else out += ch
  }
  return out
}

function unescapeXmlText(text: string): string {
  return text
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&amp;/g, '&')
}

function sanitizeXmlChars(text: string): string {
  let out = ''
  for (let i = 0; i < text.length; i++) {
    const code = text.charCodeAt(i)
    if (code === 0x9 || code === 0xa || code === 0xd || code >= 0x20) {
      out += text[i]
    }
  }
  return out
}

class SharedStringsTable {
  private readonly rawItems: string[]
  private readonly textToIndex: Map<string, number>

  private constructor(rawItems: string[], textToIndex: Map<string, number>) {
    this.rawItems = rawItems
    this.textToIndex = textToIndex
  }

  static empty(): SharedStringsTable {
    return new SharedStringsTable([], new Map())
  }

  static parse(xml: string): SharedStringsTable {
    const items: string[] = []
    const map = new Map<string, number>()
    const siRegex = /<si\b[^>]*>[\s\S]*?<\/si>/g
    const tRegex = /<t\b[^>]*>([\s\S]*?)<\/t>/g

    let siMatch: RegExpExecArray | null
    while ((siMatch = siRegex.exec(xml)) !== null) {
      const siXml = siMatch[0]
      const idx = items.length
      items.push(siXml)

      let combined = ''
      tRegex.lastIndex = 0
      let tMatch: RegExpExecArray | null
      while ((tMatch = tRegex.exec(siXml)) !== null) {
        combined += unescapeXmlText(tMatch[1])
      }
      if (!map.has(combined)) {
        map.set(combined, idx)
      }
    }
    return new SharedStringsTable(items, map)
  }

  indexOfOrAdd(rawText: string): number {
    const clean = sanitizeXmlChars(rawText)
    const existing = this.textToIndex.get(clean)
    if (existing !== undefined) return existing
    const idx = this.rawItems.length
    const spaceAttr = clean.startsWith(' ') || clean.endsWith(' ') ? ' xml:space="preserve"' : ''
    this.rawItems.push(`<si><t${spaceAttr}>${escapeXmlText(clean)}</t></si>`)
    this.textToIndex.set(clean, idx)
    return idx
  }

  toXml(totalRefCount: number): string {
    return (
      '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\r' +
      `<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${totalRefCount}" uniqueCount="${this.rawItems.length}">` +
      this.rawItems.join('') +
      '</sst>'
    )
  }
}

function escapeRegex(str: string): string {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function replaceCell(
  xml: string,
  ref: string,
  builder: (styleAttr: string, innerContent: string) => string
): string {
  const pattern = new RegExp(
    `<c r="${escapeRegex(ref)}"((?:\\s+[a-zA-Z_:][a-zA-Z0-9_.:-]*="[^"]*")*)\\s*(?:/>|>([\\s\\S]*?)</c>)`
  )
  const match = pattern.exec(xml)
  if (!match) {
    throw new Error(`Célula ${ref} não encontrada no sheet1.xml da planilha modelo.`)
  }
  const attrs = match[1] || ''
  const innerContent = match[2] || ''
  const styleMatch = attrs.match(/\bs="[^"]*"/)
  const styleAttr = styleMatch ? ` ${styleMatch[0]}` : ''
  const replacement = builder(styleAttr, innerContent)
  return xml.slice(0, match.index) + replacement + xml.slice(match.index + match[0].length)
}

function replaceTimeCell(xml: string, ref: string, timeText?: string | null): string {
  const min = parseTimeMinutes(timeText)
  return replaceCell(xml, ref, (styleAttr) => {
    if (min != null) {
      return `<c r="${ref}"${styleAttr}><v>${fractionOfDayFromMinutes(min)}</v></c>`
    }
    return `<c r="${ref}"${styleAttr}/>`
  })
}

function replaceFormulaValueCell(xml: string, ref: string, valueStr: string): string {
  return replaceCell(xml, ref, (styleAttr, innerContent) => {
    const valueTagRegex = /<v>[\s\S]*?<\/v>/
    const updatedInner = valueTagRegex.test(innerContent)
      ? innerContent.replace(valueTagRegex, () => `<v>${valueStr}</v>`)
      : `${innerContent}<v>${valueStr}</v>`
    return `<c r="${ref}"${styleAttr}>${updatedInner}</c>`
  })
}

export function updateWorkbookXml(xml: string): string {
  const withoutExtLst = xml.replace(/<extLst>[\s\S]*?<\/extLst>/g, '')
  if (withoutExtLst.includes('<calcPr/>')) {
    return withoutExtLst.replace('<calcPr/>', '<calcPr fullCalcOnLoad="1"/>')
  }
  return withoutExtLst.replace(/<calcPr\b([^>]*)\/>/g, (full, attrs: string) =>
    attrs.includes('fullCalcOnLoad') ? full : `<calcPr${attrs} fullCalcOnLoad="1"/>`
  )
}

export function updateSheetXml(
  xml: string,
  month: MonthRecord,
  vacations: VacationPeriod[] = [],
  sharedStrings: SharedStringsTable = SharedStringsTable.empty(),
  employeeName?: string,
  employeeCpf?: string
): string {
  const totalDays = daysInMonth(month.year, month.month)
  const byDay = new Map<number, DayRecord>()
  for (const d of month.days) byDay.set(d.day, d)
  const autoHolidays = holidaysForMonth(month.year, month.month)

  let result = xml
  const cleanName = employeeName?.trim() || ''
  if (cleanName) {
    result = replaceCell(result, 'D4', (styleAttr) => {
      const idx = sharedStrings.indexOfOrAdd(cleanName)
      return `<c r="D4"${styleAttr} t="s"><v>${idx}</v></c>`
    })
  }

  if (employeeCpf !== undefined) {
    const formattedCpf = formatCpf(employeeCpf)
    result = replaceCell(result, 'D5', (styleAttr) => {
      if (formattedCpf) {
        const idx = sharedStrings.indexOfOrAdd(formattedCpf)
        return `<c r="D5"${styleAttr} t="s"><v>${idx}</v></c>`
      }
      return `<c r="D5"${styleAttr}/>`
    })
  }

  result = replaceCell(result, 'D6', (styleAttr) => {
    return `<c r="D6"${styleAttr}><v>${excelSerial(month.year, month.month).toFixed(1)}</v></c>`
  })

  let totalSecondsSum = 0

  for (let day = 1; day <= 31; day++) {
    const row = day + 8
    const inMonth = day <= totalDays
    const record = inMonth ? byDay.get(day) : undefined
    const isoDate = inMonth ? toIsoDate(month.year, month.month, day) : null
    const isVacation =
      isoDate != null &&
      (record?.type === 'FERIAS' || vacations.some((v) => vacationPeriodContains(v, isoDate)))

    if (isVacation) {
      result = replaceTimeCell(result, `B${row}`, null)
      result = replaceTimeCell(result, `C${row}`, null)
      result = replaceTimeCell(result, `D${row}`, null)
      result = replaceTimeCell(result, `E${row}`, null)
      result = replaceFormulaValueCell(result, `F${row}`, '0')
    } else {
      result = replaceTimeCell(result, `B${row}`, record?.entrada)
      result = replaceTimeCell(result, `C${row}`, record?.almocoInicio)
      result = replaceTimeCell(result, `D${row}`, record?.almocoFim)
      result = replaceTimeCell(result, `E${row}`, record?.saida)

      const dayMinutes = record ? totalDayMinutes(record) : null
      const daySeconds = dayMinutes != null && dayMinutes > 0 ? dayMinutes * 60 : 0
      totalSecondsSum += daySeconds
      const fractionStr = daySeconds > 0 ? String(daySeconds / 86_400) : '0'
      result = replaceFormulaValueCell(result, `F${row}`, fractionStr)
    }

    let obs = ''
    if (isoDate != null) {
      if (isVacation) {
        obs = 'Férias'
      } else {
        const activeAutoHoliday = effectiveAutoHoliday(record, autoHolidays.get(day))
        const manualObs = (record?.observacao || '').trim()
        if (manualObs) {
          obs = manualObs
        } else if (record && record.type !== 'NORMAL') {
          if (record.type === 'ATESTADO') obs = 'Atestado'
          else if (record.type === 'FERIADO') obs = activeAutoHoliday?.name || 'Feriado'
          else if (record.type === 'FOLGA') obs = 'Folga'
          else if (record.type === 'FERIAS') obs = 'Férias'
        } else if (activeAutoHoliday) {
          obs = activeAutoHoliday.name
        }
      }
    }

    result = replaceCell(result, `G${row}`, (styleAttr) => {
      if (obs) {
        const idx = sharedStrings.indexOfOrAdd(obs)
        return `<c r="G${row}"${styleAttr} t="s"><v>${idx}</v></c>`
      }
      return `<c r="G${row}"${styleAttr}/>`
    })
  }

  const totalSumStr = totalSecondsSum > 0 ? String(totalSecondsSum / 86_400) : '0'
  result = replaceFormulaValueCell(result, 'F40', totalSumStr)
  return result
}

export function exportXlsxFromTemplate(
  templateBytes: Uint8Array,
  month: MonthRecord,
  vacations: VacationPeriod[] = [],
  employeeName?: string,
  employeeCpf?: string
): Uint8Array {
  const unpacked = unzipSync(templateBytes)
  const outputEntries: Record<string, Uint8Array> = {}

  for (const [name, content] of Object.entries(unpacked)) {
    if (name === 'xl/metadata') continue
    outputEntries[name] = content
  }

  const sharedStringsXml = outputEntries['xl/sharedStrings.xml']
    ? strFromU8(outputEntries['xl/sharedStrings.xml'])
    : '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="0" uniqueCount="0"></sst>'
  const sharedStrings = SharedStringsTable.parse(sharedStringsXml)

  const sheetBytes = outputEntries['xl/worksheets/sheet1.xml']
  if (!sheetBytes) {
    throw new Error('xl/worksheets/sheet1.xml não encontrado no modelo.')
  }

  const updatedSheet = updateSheetXml(
    strFromU8(sheetBytes),
    month,
    vacations,
    sharedStrings,
    employeeName,
    employeeCpf
  )
  outputEntries['xl/worksheets/sheet1.xml'] = strToU8(updatedSheet)

  const sharedRefsMatches = updatedSheet.match(/<c\b[^>]*\bt="s"/g)
  const totalSharedRefs = sharedRefsMatches ? sharedRefsMatches.length : 0
  outputEntries['xl/sharedStrings.xml'] = strToU8(sharedStrings.toXml(totalSharedRefs))

  if (outputEntries['xl/workbook.xml']) {
    outputEntries['xl/workbook.xml'] = strToU8(
      updateWorkbookXml(strFromU8(outputEntries['xl/workbook.xml']))
    )
  }

  if (outputEntries['xl/_rels/workbook.xml.rels']) {
    const cleanedRels = strFromU8(outputEntries['xl/_rels/workbook.xml.rels']).replace(
      /<Relationship\b[^>]*\bTarget="metadata"[^>]*\/?>/g,
      ''
    )
    outputEntries['xl/_rels/workbook.xml.rels'] = strToU8(cleanedRels)
  }

  if (outputEntries['[Content_Types].xml']) {
    const cleanedCt = strFromU8(outputEntries['[Content_Types].xml']).replace(
      /<Override\b[^>]*\bPartName="\/xl\/metadata"[^>]*\/?>/g,
      ''
    )
    outputEntries['[Content_Types].xml'] = strToU8(cleanedCt)
  }

  return zipSync(outputEntries, { level: 6 })
}
