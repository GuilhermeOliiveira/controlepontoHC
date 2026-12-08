import { digitsOnlyCpf } from './cpfUtils'
import { pad2 } from './timeUtils'

export interface TurnstileImportedDay {
  date: string // YYYY-MM-DD
  year: number
  month: number
  day: number
  firstEntry: string | null // HH:mm
  lastExit: string | null // HH:mm
  eventCount: number
}

export interface TurnstileImportPreview {
  fileName: string
  days: TurnstileImportedDay[]
  totalEventsRead: number
  filteredByCpf: boolean
  startDate: string | null
  endDate: string | null
  affectedMonths: string[] // YYYY-MM
}

type EventDirection = 'ENTRY' | 'EXIT' | 'UNKNOWN'

interface RawEvent {
  dateIso: string
  year: number
  month: number
  day: number
  minutesOfDay: number
  sortSeconds: number
  direction: EventDirection
  cpfDigits: string
}

const DATE_TIME_HEADERS = new Set([
  'DATA_HORA',
  'DATA/HORA',
  'DATAHORA',
  'DATA E HORA',
  'DATA HORA',
  'TIMESTAMP'
])
const DIRECTION_HEADERS = new Set(['DIRECAO', 'SENTIDO', 'EVENTO', 'TIPO', 'MOVIMENTO'])
const CPF_HEADERS = new Set(['CPF', 'NR_CPF', 'NUM_CPF'])

export function decodeCsvBytes(bytes: Uint8Array): string {
  if (bytes.length === 0) return ''

  if (bytes.length >= 2 && bytes[0] === 0xff && bytes[1] === 0xfe) {
    return new TextDecoder('utf-16le').decode(bytes.subarray(2))
  }
  if (bytes.length >= 2 && bytes[0] === 0xfe && bytes[1] === 0xff) {
    return new TextDecoder('utf-16be').decode(bytes.subarray(2))
  }
  if (bytes.length >= 3 && bytes[0] === 0xef && bytes[1] === 0xbb && bytes[2] === 0xbf) {
    return new TextDecoder('utf-8').decode(bytes.subarray(3))
  }

  // Heurística para UTF-16 sem BOM (comum em relatórios de catraca exportados no Windows)
  const sampleLen = Math.min(bytes.length, 256)
  let oddZeros = 0
  let evenZeros = 0
  for (let i = 0; i < sampleLen; i++) {
    if (bytes[i] === 0) {
      if (i % 2 === 1) oddZeros++
      else evenZeros++
    }
  }
  if (oddZeros > sampleLen / 4 && evenZeros < sampleLen / 10) {
    return new TextDecoder('utf-16le').decode(bytes)
  }
  if (evenZeros > sampleLen / 4 && oddZeros < sampleLen / 10) {
    return new TextDecoder('utf-16be').decode(bytes)
  }

  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes)
  } catch {
    try {
      return new TextDecoder('windows-1252').decode(bytes)
    } catch {
      return new TextDecoder('iso-8859-1').decode(bytes)
    }
  }
}

function normalizeToken(raw: string): string {
  return raw
    .replace(/^\uFEFF/, '')
    .trim()
    .replace(/^"+|"+$/g, '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toUpperCase()
}

function splitCsvLine(line: string, delimiter: string): string[] {
  const result: string[] = []
  let current = ''
  let inQuotes = false
  for (let i = 0; i < line.length; i++) {
    const ch = line[i]
    if (ch === '"') {
      if (inQuotes && i + 1 < line.length && line[i + 1] === '"') {
        current += '"'
        i++
      } else {
        inQuotes = !inQuotes
      }
    } else if (ch === delimiter && !inQuotes) {
      result.push(current.trim())
      current = ''
    } else {
      current += ch
    }
  }
  result.push(current.trim())
  return result
}

function parseDateTimeRaw(raw: string): {
  dateIso: string
  year: number
  month: number
  day: number
  minutesOfDay: number
  sortSeconds: number
} | null {
  const cleaned = raw.trim().replace(/^"+|"+$/g, '')
  if (!cleaned) return null

  let day: number
  let month: number
  let year: number
  let hour: number
  let minute: number
  let second = 0

  let m = cleaned.match(/^(\d{1,2})[/-](\d{1,2})[/-](\d{4})\s+(\d{1,2}):(\d{2})(?::(\d{2}))?$/)
  if (m) {
    day = Number(m[1])
    month = Number(m[2])
    year = Number(m[3])
    hour = Number(m[4])
    minute = Number(m[5])
    second = m[6] ? Number(m[6]) : 0
  } else {
    m = cleaned.match(/^(\d{4})-(\d{1,2})-(\d{1,2})[\sT](\d{1,2}):(\d{2})(?::(\d{2}))?$/)
    if (!m) return null
    year = Number(m[1])
    month = Number(m[2])
    day = Number(m[3])
    hour = Number(m[4])
    minute = Number(m[5])
    second = m[6] ? Number(m[6]) : 0
  }

  if (month < 1 || month > 12 || day < 1 || day > 31 || hour < 0 || hour > 23 || minute < 0 || minute > 59 || second < 0 || second > 59) {
    return null
  }
  const dtCheck = new Date(Date.UTC(year, month - 1, day))
  if (dtCheck.getUTCFullYear() !== year || dtCheck.getUTCMonth() !== month - 1 || dtCheck.getUTCDate() !== day) {
    return null
  }

  return {
    dateIso: `${year}-${pad2(month)}-${pad2(day)}`,
    year,
    month,
    day,
    minutesOfDay: hour * 60 + minute,
    sortSeconds: hour * 3600 + minute * 60 + second
  }
}

function parseDirection(raw: string): EventDirection {
  const norm = normalizeToken(raw)
  if (norm.includes('ENTRADA') || norm === 'E' || norm === 'IN') return 'ENTRY'
  if (norm.includes('SAIDA') || norm === 'S' || norm === 'OUT') return 'EXIT'
  return 'UNKNOWN'
}

export function parseTurnstileCsv(
  bytes: Uint8Array,
  fileName = 'catraca.csv',
  preferredCpf = ''
): TurnstileImportPreview {
  const text = decodeCsvBytes(bytes).replace(/^\uFEFF/, '')
  const lines = text
    .split(/\r?\n/)
    .map((l) => l.trimEnd())
    .filter((l) => l.trim().length > 0)

  if (lines.length < 2) {
    throw new Error('O arquivo selecionado não contém registros de catraca válidos.')
  }

  const headerLine = lines[0]
  const semiCount = (headerLine.match(/;/g) || []).length
  const commaCount = (headerLine.match(/,/g) || []).length
  const delimiter = semiCount >= commaCount ? ';' : ','

  const headers = splitCsvLine(headerLine, delimiter).map(normalizeToken)
  const dateTimeIdx = headers.findIndex((h) => DATE_TIME_HEADERS.has(h))
  if (dateTimeIdx < 0) {
    throw new Error('Coluna DATA_HORA não encontrada no cabeçalho do arquivo CSV.')
  }
  const directionIdx = headers.findIndex((h) => DIRECTION_HEADERS.has(h))
  const cpfIdx = headers.findIndex((h) => CPF_HEADERS.has(h))

  const parsedEvents: RawEvent[] = []
  for (let i = 1; i < lines.length; i++) {
    const cols = splitCsvLine(lines[i], delimiter)
    if (dateTimeIdx >= cols.length) continue
    const dt = parseDateTimeRaw(cols[dateTimeIdx])
    if (!dt) continue

    const direction = directionIdx >= 0 && directionIdx < cols.length ? parseDirection(cols[directionIdx]) : 'UNKNOWN'
    const cpfDigits = cpfIdx >= 0 && cpfIdx < cols.length ? digitsOnlyCpf(cols[cpfIdx]) : ''

    parsedEvents.push({
      ...dt,
      direction,
      cpfDigits
    })
  }

  if (parsedEvents.length === 0) {
    throw new Error('Nenhum registro com data e hora válidos foi encontrado no arquivo.')
  }

  const cleanPreferredCpf = digitsOnlyCpf(preferredCpf)
  const distinctCpfs = new Set(parsedEvents.map((e) => e.cpfDigits).filter((c) => c.length === 11))
  const shouldFilterByCpf =
    distinctCpfs.size > 1 && cleanPreferredCpf.length === 11 && distinctCpfs.has(cleanPreferredCpf)

  const relevantEvents = shouldFilterByCpf
    ? parsedEvents.filter((e) => e.cpfDigits === cleanPreferredCpf)
    : parsedEvents

  const byDate = new Map<string, RawEvent[]>()
  for (const ev of relevantEvents) {
    const list = byDate.get(ev.dateIso)
    if (list) list.push(ev)
    else byDate.set(ev.dateIso, [ev])
  }

  const sortedDates = Array.from(byDate.keys()).sort()
  const days: TurnstileImportedDay[] = sortedDates.map((dateIso) => {
    const sorted = (byDate.get(dateIso) || []).slice().sort((a, b) => a.sortSeconds - b.sortSeconds)
    const entries = sorted.filter((e) => e.direction === 'ENTRY')
    const exits = sorted.filter((e) => e.direction === 'EXIT')

    let firstEntryMin: number | null = null
    if (entries.length > 0) {
      firstEntryMin = entries[0].minutesOfDay
    } else if (directionIdx < 0 && sorted.length > 0) {
      firstEntryMin = sorted[0].minutesOfDay
    }

    let lastExitMin: number | null = null
    if (exits.length > 0) {
      lastExitMin = exits[exits.length - 1].minutesOfDay
    } else if (directionIdx < 0 && sorted.length >= 2) {
      lastExitMin = sorted[sorted.length - 1].minutesOfDay
    }

    if (firstEntryMin != null && lastExitMin != null && lastExitMin < firstEntryMin) {
      const validExits = exits.filter((e) => e.minutesOfDay >= firstEntryMin!)
      lastExitMin = validExits.length > 0 ? validExits[validExits.length - 1].minutesOfDay : null
    }

    const fmtMin = (m: number | null): string | null =>
      m == null ? null : `${pad2(Math.floor(m / 60))}:${pad2(m % 60)}`

    return {
      date: dateIso,
      year: sorted[0].year,
      month: sorted[0].month,
      day: sorted[0].day,
      firstEntry: fmtMin(firstEntryMin),
      lastExit: fmtMin(lastExitMin),
      eventCount: sorted.length
    }
  })

  const affectedMonths = Array.from(new Set(days.map((d) => `${d.year}-${pad2(d.month)}`))).sort()

  return {
    fileName,
    days,
    totalEventsRead: relevantEvents.length,
    filteredByCpf: shouldFilterByCpf,
    startDate: days.length > 0 ? days[0].date : null,
    endDate: days.length > 0 ? days[days.length - 1].date : null,
    affectedMonths
  }
}
