import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  AlertTriangle,
  Clock,
  FileSpreadsheet,
  Moon,
  Plus,
  RefreshCw,
  Sun,
  TrendingUp,
  Upload,
  User as UserIcon,
  X
} from 'lucide-react'
import type { ThemeMode } from '../lib/theme'
import { digitsOnlyCpf, formatCpf, isValidCpf } from '../lib/cpfUtils'
import { holidayOn, holidaysForMonth } from '../lib/holidays'
import {
  countVisiblePending,
  userInitials,
  vacationPeriodContains,
  type DayRecord,
  type DefaultTimes,
  type MonthRecord,
  type UserProfile,
  type VacationConfig
} from '../lib/models'
import { pontoRepo } from '../lib/pontoRepository'
import { supabase } from '../lib/supabase'
import {
  computeMonthSummary,
  computeOvertimeCycleSummary,
  computeYearSummary,
  daysInMonth,
  dayOfWeekUtc,
  effectiveAutoHoliday,
  exceedsDailyLimit,
  formatTimeClock,
  overtimeCycleForDate,
  overtimeCyclesForYear,
  pad2,
  parseTimeMinutes,
  toIsoDate
} from '../lib/timeUtils'
import { parseTurnstileCsv, type TurnstileImportPreview } from '../lib/turnstileCsv'
import { exportXlsxFromTemplate } from '../lib/xlsxExporter'
import { isZipBytes, parseHoursXlsx, type XlsxImportPreview } from '../lib/xlsxImporter'
import { FeriasPage } from './FeriasPage'
import { HorasExtrasPage } from './HorasExtrasPage'
import { PerfilPage } from './PerfilPage'
import { PontoPage } from './PontoPage'

type AppTab = 'PONTO' | 'HORAS_EXTRAS' | 'FERIAS' | 'PERFIL'

interface AppShellProps {
  initialProfile: UserProfile
  theme: ThemeMode
  onToggleTheme: () => void
  onSignedOut: () => void
}

function fmtBrDate(iso: string): string {
  const [y, m, d] = iso.split('-')
  return `${d}/${m}/${y}`
}

export function AppShell({
  initialProfile,
  theme,
  onToggleTheme,
  onSignedOut
}: AppShellProps) {
  const now = new Date()
  const [tab, setTab] = useState<AppTab>('PONTO')
  const [profile, setProfile] = useState<UserProfile>(initialProfile)
  const [selectedYear, setSelectedYear] = useState(now.getFullYear())
  const [selectedMonth, setSelectedMonth] = useState(now.getMonth() + 1)
  const [overtimeYear, setOvertimeYear] = useState(now.getFullYear())

  const [monthRecord, setMonthRecord] = useState<MonthRecord>(() =>
    pontoRepo.loadMonthLocal(initialProfile.id, now.getFullYear(), now.getMonth() + 1)
  )
  const [yearMonths, setYearMonths] = useState<Map<number, MonthRecord>>(() =>
    pontoRepo.loadYearLocal(initialProfile.id, now.getFullYear())
  )
  const [monthsByYear, setMonthsByYear] = useState<Map<number, Map<number, MonthRecord>>>(() => {
    const yNow = now.getFullYear()
    const map = new Map<number, Map<number, MonthRecord>>()
    for (const y of [yNow - 1, yNow, yNow + 1]) {
      map.set(y, pontoRepo.loadYearLocal(initialProfile.id, y))
    }
    return map
  })
  const [defaults, setDefaults] = useState<DefaultTimes>(() =>
    pontoRepo.loadDefaultsLocal(initialProfile.id)
  )
  const [vacations, setVacations] = useState<VacationConfig>(() =>
    pontoRepo.loadVacationsLocal(initialProfile.id)
  )

  const [isOnline, setIsOnline] = useState(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : true
  )
  const [isSyncing, setIsSyncing] = useState(false)
  const [pendingCount, setPendingCount] = useState(0)
  const [toastMsg, setToastMsg] = useState<string | null>(null)

  const [showFabMenu, setShowFabMenu] = useState(false)
  const [csvPreview, setCsvPreview] = useState<TurnstileImportPreview | null>(null)
  const [includeDefaultLunch, setIncludeDefaultLunch] = useState(true)
  const [overwriteExisting, setOverwriteExisting] = useState(true)
  const [xlsxPreview, setXlsxPreview] = useState<XlsxImportPreview | null>(null)
  const [xlsxOverwriteExisting, setXlsxOverwriteExisting] = useState(true)
  const [showMissingCpfModal, setShowMissingCpfModal] = useState(false)

  const fileInputRef = useRef<HTMLInputElement | null>(null)
  const inFlightGenerations = useRef<Map<string, number>>(new Map())
  const nextGenId = useRef(0)
  const syncedYearsRef = useRef<Set<number>>(new Set())

  const showToast = useCallback((msg: string) => {
    setToastMsg(msg)
  }, [])

  useEffect(() => {
    if (!toastMsg) return
    const timer = window.setTimeout(() => setToastMsg(null), 4200)
    return () => window.clearTimeout(timer)
  }, [toastMsg])

  const refreshFromLocal = useCallback(
    (uid: string, sYear = selectedYear, sMonth = selectedMonth, oYear = overtimeYear) => {
      setMonthRecord(pontoRepo.loadMonthLocal(uid, sYear, sMonth))
      setYearMonths(pontoRepo.loadYearLocal(uid, oYear))
      const tYear = new Date().getFullYear()
      const yearsNeeded = Array.from(new Set([tYear - 1, tYear, tYear + 1, sYear, oYear, oYear + 1]))
      const byYear = new Map<number, Map<number, MonthRecord>>()
      for (const y of yearsNeeded) {
        byYear.set(y, pontoRepo.loadYearLocal(uid, y))
      }
      setMonthsByYear(byYear)
      setDefaults(pontoRepo.loadDefaultsLocal(uid))
      setVacations(pontoRepo.loadVacationsLocal(uid))
      const q = pontoRepo.loadPendingQueue(uid)
      const visCount = countVisiblePending(q, new Set(inFlightGenerations.current.keys()))
      setPendingCount(visCount)
    },
    [selectedYear, selectedMonth, overtimeYear]
  )

  const refreshPendingFlag = useCallback((uid: string) => {
    const q = pontoRepo.loadPendingQueue(uid)
    const visCount = countVisiblePending(q, new Set(inFlightGenerations.current.keys()))
    setPendingCount(visCount)
  }, [])

  // Online / Offline listeners
  useEffect(() => {
    const onOnline = () => setIsOnline(true)
    const onOffline = () => setIsOnline(false)
    window.addEventListener('online', onOnline)
    window.addEventListener('offline', onOffline)
    return () => {
      window.removeEventListener('online', onOnline)
      window.removeEventListener('offline', onOffline)
    }
  }, [])

  // Initial Cloud Pull + Realtime Sync with Android App
  useEffect(() => {
    const uid = profile.id
    if (!uid) return
    let active = true

    async function syncYears() {
      if (!navigator.onLine) return
      const curNow = new Date()
      const curYear = curNow.getFullYear()
      const curMonth = curNow.getMonth() + 1
      const adjacentCycleYear =
        curMonth === 1 ? curYear - 1 : curMonth >= 10 ? curYear + 1 : null
      const years = Array.from(
        new Set([
          selectedYear,
          overtimeYear,
          overtimeYear + 1,
          curYear,
          ...(adjacentCycleYear != null ? [adjacentCycleYear] : [])
        ])
      )
      for (const y of years) {
        const st = await pontoRepo.pullFromCloud(uid, y)
        if (st === 'SUCCESS') syncedYearsRef.current.add(y)
      }
      if (active) {
        refreshFromLocal(uid, selectedYear, selectedMonth, overtimeYear)
      }
    }

    syncYears()

    const channel = supabase
      .channel(`ponto_realtime_${uid}`)
      .on(
        'postgres_changes',
        { event: '*', schema: 'public', table: 'time_records', filter: `user_id=eq.${uid}` },
        () => {
          void syncYears()
        }
      )
      .on(
        'postgres_changes',
        { event: '*', schema: 'public', table: 'vacations', filter: `user_id=eq.${uid}` },
        () => {
          void syncYears()
        }
      )
      .on(
        'postgres_changes',
        { event: '*', schema: 'public', table: 'profiles', filter: `id=eq.${uid}` },
        () => {
          void syncYears()
        }
      )
      .subscribe()

    return () => {
      active = false
      void supabase.removeChannel(channel)
    }
  }, [profile.id, selectedYear, overtimeYear, selectedMonth, refreshFromLocal])

  const saveAndTrySyncMonth = useCallback(
    (month: MonthRecord) => {
      const uid = profile.id
      const syncKey = `month:${month.year}-${pad2(month.month)}`
      if (uid && navigator.onLine) {
        const gen = ++nextGenId.current
        inFlightGenerations.current.set(syncKey, gen)
        pontoRepo.saveMonthLocal(uid, month)
        refreshPendingFlag(uid)

        void pontoRepo.pushMonthToCloud(uid, month.year, month.month).then(() => {
          if (inFlightGenerations.current.get(syncKey) === gen) {
            inFlightGenerations.current.delete(syncKey)
          }
          refreshPendingFlag(uid)
        })
      } else {
        pontoRepo.saveMonthLocal(uid, month)
        refreshPendingFlag(uid)
      }
    },
    [profile.id, refreshPendingFlag]
  )

  const saveAndTrySyncVacations = useCallback(
    (cfg: VacationConfig) => {
      const uid = profile.id
      const syncKey = 'vacations'
      if (uid && navigator.onLine) {
        const gen = ++nextGenId.current
        inFlightGenerations.current.set(syncKey, gen)
        pontoRepo.saveVacationsLocal(uid, cfg)
        refreshPendingFlag(uid)

        void pontoRepo.pushVacationsToCloud(uid).then(() => {
          if (inFlightGenerations.current.get(syncKey) === gen) {
            inFlightGenerations.current.delete(syncKey)
          }
          refreshPendingFlag(uid)
        })
      } else {
        pontoRepo.saveVacationsLocal(uid, cfg)
        refreshPendingFlag(uid)
      }
    },
    [profile.id, refreshPendingFlag]
  )

  const saveAndTrySyncDefaults = useCallback(
    (newDef: DefaultTimes) => {
      const uid = profile.id
      const syncKey = 'defaults'
      if (uid && navigator.onLine) {
        const gen = ++nextGenId.current
        inFlightGenerations.current.set(syncKey, gen)
        pontoRepo.saveDefaultsLocal(uid, newDef)
        refreshPendingFlag(uid)

        void pontoRepo.pushDefaultsToCloud(uid).then(() => {
          if (inFlightGenerations.current.get(syncKey) === gen) {
            inFlightGenerations.current.delete(syncKey)
          }
          refreshPendingFlag(uid)
        })
      } else {
        pontoRepo.saveDefaultsLocal(uid, newDef)
        refreshPendingFlag(uid)
      }
    },
    [profile.id, refreshPendingFlag]
  )

  async function handlePushPending() {
    if (!navigator.onLine) {
      setIsOnline(false)
      showToast('Sem conexão com a internet no momento. Suas alterações continuam salvas.')
      return
    }
    setIsSyncing(true)
    const st = await pontoRepo.pushAllPendingToCloud(profile.id)
    setIsSyncing(false)
    refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
    if (st === 'SUCCESS') {
      showToast('Alterações enviadas com sucesso!')
    } else if (st === 'TABLES_NOT_CREATED') {
      showToast('Tabelas não encontradas no banco (404). Verifique supabase_schema.sql.')
    } else {
      const detail = pontoRepo.lastSyncError ? ` (${pontoRepo.lastSyncError})` : ''
      showToast(`Falha ao enviar alterações${detail}. Continuam salvas localmente.`)
    }
  }

  function switchMonth(newYear: number, newMonth: number) {
    setSelectedYear(newYear)
    setSelectedMonth(newMonth)
    refreshFromLocal(profile.id, newYear, newMonth, overtimeYear)
  }

  function applyNormalizedDay(month: MonthRecord, record: DayRecord): MonthRecord {
    const isEmpty =
      !record.entrada &&
      !record.almocoInicio &&
      !record.almocoFim &&
      !record.saida &&
      !record.observacao.trim() &&
      record.type === 'NORMAL' &&
      !record.ignoreAutoHoliday

    const updated = isEmpty
      ? month.days.filter((d) => d.day !== record.day)
      : [...month.days.filter((d) => d.day !== record.day), record].sort((a, b) => a.day - b.day)

    return { ...month, days: updated }
  }

  function handleUpdateDay(record: DayRecord) {
    if (exceedsDailyLimit(record)) {
      showToast('Máximo permitido é de 10:00 diárias. Ajuste os horários.')
      return
    }
    const iso = toIsoDate(selectedYear, selectedMonth, record.day)
    const normalized: DayRecord = holidayOn(iso) ? record : { ...record, ignoreAutoHoliday: false }
    const nextMonth = applyNormalizedDay(monthRecord, normalized)
    saveAndTrySyncMonth(nextMonth)
    refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
  }

  function handlePunchNow() {
    const rightNow = new Date()
    const y = rightNow.getFullYear()
    const m = rightNow.getMonth() + 1
    const d = rightNow.getDate()
    const hhmm = formatTimeClock(rightNow.getHours() * 60 + rightNow.getMinutes())

    const base =
      y === selectedYear && m === selectedMonth ? monthRecord : pontoRepo.loadMonthLocal(profile.id, y, m)
    const existing: DayRecord = base.days.find((x) => x.day === d) ?? {
      day: d,
      entrada: null,
      almocoInicio: null,
      almocoFim: null,
      saida: null,
      observacao: '',
      type: 'NORMAL'
    }

    let updated: DayRecord
    let label: string
    if (!existing.entrada) {
      updated = { ...existing, entrada: hhmm }
      label = 'Entrada'
    } else if (!existing.almocoInicio) {
      updated = { ...existing, almocoInicio: hhmm }
      label = 'Início do Almoço'
    } else if (!existing.almocoFim) {
      updated = { ...existing, almocoFim: hhmm }
      label = 'Fim do Almoço'
    } else if (!existing.saida) {
      updated = { ...existing, saida: hhmm }
      label = 'Saída'
    } else {
      showToast('Todos os 4 horários de hoje já estão preenchidos.')
      return
    }

    const nextMonth = applyNormalizedDay(base, updated)
    saveAndTrySyncMonth(nextMonth)
    setSelectedYear(y)
    setSelectedMonth(m)
    refreshFromLocal(profile.id, y, m, overtimeYear)
    const capMsg = exceedsDailyLimit(updated) ? ' (limite máximo de 10:00 diárias aplicado)' : ''
    showToast(`${label} registrada às ${hhmm}${capMsg}`)
  }

  function handleFillWeekdays() {
    const autoHolidays = holidaysForMonth(selectedYear, selectedMonth)
    const byDay = new Map<number, DayRecord>(monthRecord.days.map((d) => [d.day, d]))
    let count = 0

    for (let day = 1; day <= daysInMonth(selectedYear, selectedMonth); day++) {
      const dow = dayOfWeekUtc(selectedYear, selectedMonth, day)
      if (dow === 0 || dow === 6) continue

      const existing = byDay.get(day)
      if (effectiveAutoHoliday(existing, autoHolidays.get(day))) continue
      const iso = toIsoDate(selectedYear, selectedMonth, day)
      if (vacations.periods.some((v) => vacationPeriodContains(v, iso))) continue
      if (existing && existing.type !== 'NORMAL') continue

      const emptyTimes =
        !existing || (!existing.entrada && !existing.almocoInicio && !existing.almocoFim && !existing.saida)
      const noObs = !existing || !existing.observacao.trim()
      if (emptyTimes && noObs) {
        byDay.set(day, {
          day,
          entrada: defaults.entrada,
          almocoInicio: defaults.almocoInicio,
          almocoFim: defaults.almocoFim,
          saida: defaults.saida,
          observacao: '',
          type: 'NORMAL',
          ignoreAutoHoliday: Boolean(existing?.ignoreAutoHoliday)
        })
        count++
      }
    }

    const nextMonth: MonthRecord = {
      year: selectedYear,
      month: selectedMonth,
      days: Array.from(byDay.values()).sort((a, b) => a.day - b.day)
    }
    saveAndTrySyncMonth(nextMonth)
    refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
    showToast(
      count > 0
        ? `${count} dias úteis preenchidos (feriados BR/SP e férias ignorados).`
        : 'Nenhum dia útil elegível vazio para preencher.'
    )
  }

  function handleRemoveHoliday(dateIso: string) {
    const [y, m, d] = dateIso.split('-').map(Number)
    const base =
      y === selectedYear && m === selectedMonth ? monthRecord : pontoRepo.loadMonthLocal(profile.id, y, m)
    const auto = holidayOn(dateIso)
    const existing: DayRecord = base.days.find((x) => x.day === d) ?? {
      day: d,
      entrada: null,
      almocoInicio: null,
      almocoFim: null,
      saida: null,
      observacao: '',
      type: 'NORMAL'
    }

    const trimObs = existing.observacao.trim().toLowerCase()
    const clearObs =
      existing.type === 'FERIADO' ||
      (auto != null && trimObs === auto.name.toLowerCase()) ||
      trimObs === 'feriado'

    const nextRec: DayRecord = {
      ...existing,
      type: 'NORMAL',
      ignoreAutoHoliday: Boolean(auto),
      observacao: clearObs ? '' : existing.observacao
    }
    const nextMonth = applyNormalizedDay(base, nextRec)
    saveAndTrySyncMonth(nextMonth)
    refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
    showToast(`Feriado removido de ${fmtBrDate(dateIso)}.`)
  }

  function handleRestoreHoliday(dateIso: string) {
    const [y, m, d] = dateIso.split('-').map(Number)
    const base =
      y === selectedYear && m === selectedMonth ? monthRecord : pontoRepo.loadMonthLocal(profile.id, y, m)
    const existing = base.days.find((x) => x.day === d)
    if (!existing) return
    const nextRec: DayRecord = {
      ...existing,
      ignoreAutoHoliday: false,
      type: existing.type === 'FERIADO' ? 'NORMAL' : existing.type
    }
    const nextMonth = applyNormalizedDay(base, nextRec)
    saveAndTrySyncMonth(nextMonth)
    refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
    showToast(`Feriado restaurado em ${fmtBrDate(dateIso)}.`)
  }

  function handleMoveHoliday(fromDate: string, toDate: string, holidayName: string) {
    if (fromDate === toDate) {
      showToast('Escolha uma data diferente para mover o feriado.')
      return
    }
    const [fy, fm, fd] = fromDate.split('-').map(Number)
    const [ty, tm, td] = toDate.split('-').map(Number)
    const cleanName = holidayName.trim() || 'Feriado'

    const clearSource = (base: MonthRecord): MonthRecord => {
      const autoFrom = holidayOn(fromDate)
      const ex = base.days.find((x) => x.day === fd) ?? {
        day: fd,
        entrada: null,
        almocoInicio: null,
        almocoFim: null,
        saida: null,
        observacao: '',
        type: 'NORMAL'
      }
      const trim = ex.observacao.trim().toLowerCase()
      const clearObs =
        ex.type === 'FERIADO' ||
        trim === cleanName.toLowerCase() ||
        (autoFrom != null && trim === autoFrom.name.toLowerCase()) ||
        trim === 'feriado'
      return applyNormalizedDay(base, {
        ...ex,
        type: 'NORMAL',
        ignoreAutoHoliday: Boolean(autoFrom),
        observacao: clearObs ? '' : ex.observacao
      })
    }

    const applyTarget = (base: MonthRecord): MonthRecord => {
      const ex = base.days.find((x) => x.day === td) ?? {
        day: td,
        entrada: null,
        almocoInicio: null,
        almocoFim: null,
        saida: null,
        observacao: '',
        type: 'NORMAL'
      }
      return applyNormalizedDay(base, {
        ...ex,
        type: 'FERIADO',
        ignoreAutoHoliday: false,
        observacao: cleanName
      })
    }

    if (fy === ty && fm === tm) {
      const base =
        fy === selectedYear && fm === selectedMonth
          ? monthRecord
          : pontoRepo.loadMonthLocal(profile.id, fy, fm)
      const updated = applyTarget(clearSource(base))
      saveAndTrySyncMonth(updated)
    } else {
      const fromBase =
        fy === selectedYear && fm === selectedMonth
          ? monthRecord
          : pontoRepo.loadMonthLocal(profile.id, fy, fm)
      const toBase =
        ty === selectedYear && tm === selectedMonth
          ? monthRecord
          : pontoRepo.loadMonthLocal(profile.id, ty, tm)
      saveAndTrySyncMonth(clearSource(fromBase))
      saveAndTrySyncMonth(applyTarget(toBase))
    }

    refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
    showToast(`Feriado "${cleanName}" movido para ${fmtBrDate(toDate)}.`)
  }

  async function performExportXlsx() {
    try {
      const res = await fetch('/planilha_template.xlsx')
      if (!res.ok) throw new Error('Modelo planilha_template.xlsx não encontrado.')
      const templateBuf = new Uint8Array(await res.arrayBuffer())
      const exported = exportXlsxFromTemplate(
        templateBuf,
        monthRecord,
        vacations.periods,
        profile.fullName,
        profile.cpf
      )
      const safeBytes = new Uint8Array(exported)
      const blob = new Blob([safeBytes.buffer], {
        type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
      })
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = `Planilha de Horas ${pad2(selectedMonth)}.xlsx`
      document.body.appendChild(a)
      a.click()
      a.remove()
      URL.revokeObjectURL(url)
      showToast(`Planilha de Horas ${pad2(selectedMonth)}.xlsx baixada com sucesso!`)
    } catch (err) {
      showToast(`Erro ao exportar planilha: ${err instanceof Error ? err.message : 'desconhecido'}`)
    }
  }

  function handleExportXlsx() {
    if (digitsOnlyCpf(profile.cpf).length < 11) {
      setShowMissingCpfModal(true)
      return
    }
    void performExportXlsx()
  }

  async function handleFileSelected(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    try {
      const buf = new Uint8Array(await file.arrayBuffer())
      if (isZipBytes(buf) || file.name.toLowerCase().endsWith('.xlsx')) {
        const preview = parseHoursXlsx(buf, file.name, selectedYear, selectedMonth)
        setXlsxOverwriteExisting(true)
        setXlsxPreview(preview)
      } else {
        const preview = parseTurnstileCsv(buf, file.name, profile.cpf)
        setIncludeDefaultLunch(true)
        setOverwriteExisting(true)
        setCsvPreview(preview)
      }
    } catch (err) {
      showToast(
        `Não foi possível ler a planilha: ${err instanceof Error ? err.message : 'formato inválido'}`
      )
    }
  }

  function handleConfirmXlsxImport() {
    if (!xlsxPreview) return
    const preview = xlsxPreview
    setXlsxPreview(null)

    let importedCount = 0
    let targetYear = selectedYear
    let targetMonth = selectedMonth

    for (const impMonth of preview.months) {
      if (impMonth.days.length === 0) continue
      const base =
        impMonth.year === selectedYear && impMonth.month === selectedMonth
          ? monthRecord
          : pontoRepo.loadMonthLocal(profile.id, impMonth.year, impMonth.month)

      let updated = base
      for (const impDay of impMonth.days) {
        const existing = updated.days.find((d) => d.day === impDay.day)
        const hasExisting =
          existing != null &&
          (Boolean(existing.entrada) || Boolean(existing.saida) || existing.type !== 'NORMAL')
        if (hasExisting && !xlsxOverwriteExisting) continue

        updated = applyNormalizedDay(updated, {
          day: impDay.day,
          entrada: impDay.entrada,
          almocoInicio: impDay.almocoInicio,
          almocoFim: impDay.almocoFim,
          saida: impDay.saida,
          observacao: impDay.observacao,
          type: impDay.type,
          ignoreAutoHoliday: existing?.ignoreAutoHoliday
        })
        importedCount++
      }

      saveAndTrySyncMonth(updated)
      targetYear = impMonth.year
      targetMonth = impMonth.month
    }

    setSelectedYear(targetYear)
    setSelectedMonth(targetMonth)
    refreshFromLocal(profile.id, targetYear, targetMonth, overtimeYear)
    showToast(
      `Planilha importada: ${importedCount} dia(s) em ${preview.months.length} mês(es).`
    )
  }

  function handleConfirmTurnstileImport() {
    if (!csvPreview) return
    const preview = csvPreview
    setCsvPreview(null)

    const defAlmIni = parseTimeMinutes(defaults.almocoInicio)
    const defAlmFim = parseTimeMinutes(defaults.almocoFim)
    const byYm = new Map<string, typeof preview.days>()

    for (const d of preview.days) {
      const key = `${d.year}-${pad2(d.month)}`
      const arr = byYm.get(key)
      if (arr) arr.push(d)
      else byYm.set(key, [d])
    }

    let importedCount = 0
    let cappedCount = 0
    const updatedKeys: string[] = []

    for (const [ymKey, items] of byYm.entries()) {
      const [yNum, mNum] = ymKey.split('-').map(Number)
      const base =
        yNum === selectedYear && mNum === selectedMonth
          ? monthRecord
          : pontoRepo.loadMonthLocal(profile.id, yNum, mNum)
      const dayMap = new Map<number, DayRecord>(base.days.map((d) => [d.day, d]))
      let changed = false

      for (const item of items) {
        const existing = dayMap.get(item.day)
        const hasTimes =
          existing != null &&
          Boolean(existing.entrada || existing.almocoInicio || existing.almocoFim || existing.saida)
        if (!overwriteExisting && hasTimes) continue

        const entMin = parseTimeMinutes(item.firstEntry)
        const saiMin = parseTimeMinutes(item.lastExit)
        const applyLunch =
          includeDefaultLunch &&
          entMin != null &&
          saiMin != null &&
          defAlmIni != null &&
          defAlmFim != null &&
          entMin < defAlmIni &&
          saiMin > defAlmFim

        const nextRec: DayRecord = {
          day: item.day,
          entrada: item.firstEntry,
          almocoInicio: applyLunch ? defaults.almocoInicio : null,
          almocoFim: applyLunch ? defaults.almocoFim : null,
          saida: item.lastExit,
          observacao: existing?.observacao ?? '',
          type: existing?.type ?? 'NORMAL',
          ignoreAutoHoliday: Boolean(existing?.ignoreAutoHoliday)
        }
        dayMap.set(item.day, nextRec)
        importedCount++
        changed = true
        if (exceedsDailyLimit(nextRec)) cappedCount++
      }

      if (changed) {
        saveAndTrySyncMonth({
          year: yNum,
          month: mNum,
          days: Array.from(dayMap.values()).sort((a, b) => a.day - b.day)
        })
        updatedKeys.push(ymKey)
      }
    }

    if (updatedKeys.length === 0) {
      showToast('Nenhum dia novo para importar (todos os dias já estavam preenchidos).')
      return
    }

    const curKey = `${selectedYear}-${pad2(selectedMonth)}`
    let targetY = selectedYear
    let targetM = selectedMonth
    if (!updatedKeys.includes(curKey)) {
      const latest = updatedKeys.sort()[updatedKeys.length - 1]
      const [ly, lm] = latest.split('-').map(Number)
      targetY = ly
      targetM = lm
      setSelectedYear(ly)
      setSelectedMonth(lm)
    }

    refreshFromLocal(profile.id, targetY, targetM, overtimeYear)
    const capNotice = cappedCount > 0 ? ` (${cappedCount} dia(s) com limite de 10:00 aplicado).` : ''
    showToast(`${importedCount} dia(s) importado(s) em ${updatedKeys.length} mês(es)!${capNotice}`)
  }

  async function handleUpdateProfile(fullName: string, cpfDigits: string) {
    const cleanName = fullName.trim()
    if (cleanName.length < 3) {
      showToast('Informe um nome válido.')
      return
    }
    if (cpfDigits && !isValidCpf(cpfDigits)) {
      showToast('CPF inválido.')
      return
    }
    const updated: UserProfile = {
      ...profile,
      fullName: cleanName,
      cpf: cpfDigits ? formatCpf(cpfDigits) : ''
    }
    setProfile(updated)
    try {
      await supabase.auth.updateUser({
        data: { full_name: updated.fullName, cpf: updated.cpf }
      })
      await pontoRepo.upsertProfileToCloud(updated, defaults, vacations.annualAllowanceDays)
      showToast('Perfil atualizado com sucesso.')
    } catch {
      showToast('Perfil salvo localmente; verifique a conexão para sincronizar.')
    }
  }

  async function handleChangePassword(newPass: string, confirmPass: string) {
    if (newPass.length < 6) {
      showToast('A nova senha deve ter no mínimo 6 caracteres.')
      return
    }
    if (newPass !== confirmPass) {
      showToast('As senhas não coincidem.')
      return
    }
    const { error } = await supabase.auth.updateUser({ password: newPass })
    if (error) showToast(`Erro ao alterar senha: ${error.message}`)
    else showToast('Senha atualizada com sucesso!')
  }

  async function handleSignOut() {
    await supabase.auth.signOut()
    onSignedOut()
  }

  const lookupMonthRecord = useCallback(
    (y: number, m: number): MonthRecord | undefined => {
      if (y === selectedYear && m === selectedMonth) return monthRecord
      return monthsByYear.get(y)?.get(m)
    },
    [monthsByYear, monthRecord, selectedYear, selectedMonth]
  )

  const monthSummary = useMemo(
    () => computeMonthSummary(monthRecord, defaults, vacations.periods),
    [monthRecord, defaults, vacations.periods]
  )
  const yearSummary = useMemo(
    () => computeYearSummary(overtimeYear, yearMonths, defaults, vacations.periods),
    [overtimeYear, yearMonths, defaults, vacations.periods]
  )
  const todayIso = useMemo(() => {
    const d = new Date()
    return toIsoDate(d.getFullYear(), d.getMonth() + 1, d.getDate())
  }, [selectedYear, selectedMonth, overtimeYear])
  const currentCycle = useMemo(() => {
    const d = new Date()
    const def = overtimeCycleForDate(d.getFullYear(), d.getMonth() + 1)
    return computeOvertimeCycleSummary(def, lookupMonthRecord, defaults, vacations.periods, todayIso)
  }, [lookupMonthRecord, defaults, vacations.periods, todayIso])
  const yearCycles = useMemo(() => {
    return overtimeCyclesForYear(overtimeYear).map((def) =>
      computeOvertimeCycleSummary(def, lookupMonthRecord, defaults, vacations.periods, todayIso)
    )
  }, [overtimeYear, lookupMonthRecord, defaults, vacations.periods, todayIso])

  const navItems: { id: AppTab; label: string; subtitle: string; icon: typeof Clock }[] = [
    { id: 'PONTO', label: 'Ponto', subtitle: 'Registro diário', icon: Clock },
    { id: 'HORAS_EXTRAS', label: 'Extras', subtitle: 'Banco de horas', icon: TrendingUp },
    { id: 'FERIAS', label: 'Férias', subtitle: 'Saldo e períodos', icon: Sun },
    { id: 'PERFIL', label: 'Perfil', subtitle: 'Conta e regras', icon: UserIcon }
  ]

  const currentTabInfo = navItems.find((n) => n.id === tab)!

  return (
    <div className="min-h-screen bg-[#F8FAFC] text-[#1E293B] flex flex-col lg:flex-row">
      {/* Hidden Spreadsheet (.xlsx / .csv) File Input */}
      <input
        ref={fileInputRef}
        type="file"
        accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv,*/*"
        onChange={handleFileSelected}
        className="hidden"
      />

      {/* Desktop Fixed Sidebar */}
      <aside className="hidden lg:flex lg:flex-col lg:w-64 lg:shrink-0 bg-white border-r border-[#E2E8F0] p-5 justify-between sticky top-0 h-screen">
        <div className="space-y-6">
          <div className="flex items-center gap-3 px-2">
            <div className="w-10 h-10 rounded-xl bg-[#2563EB] flex items-center justify-center text-white shrink-0">
              <Clock className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <h1 className="text-base font-extrabold tracking-tight truncate">ControlePontoHC</h1>
              <p className="text-[11px] text-[#475569]">Portal Web Integrado</p>
            </div>
          </div>

          <nav className="space-y-1.5" aria-label="Navegação principal">
            {navItems.map((item) => {
              const Icon = item.icon
              const active = tab === item.id
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setTab(item.id)}
                  className={`w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-semibold transition-colors ${
                    active
                      ? 'bg-[#2563EB] text-white shadow-xs'
                      : 'text-[#475569] hover:bg-[#E9EFF8] hover:text-[#1E293B]'
                  }`}
                >
                  <Icon className="w-4 h-4 shrink-0" />
                  <span>{item.label}</span>
                </button>
              )
            })}
          </nav>

          <div className="pt-4 border-t border-[#E2E8F0] space-y-2">
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="w-full h-11 px-3.5 rounded-xl bg-[#EA580C] text-black font-bold text-xs hover:opacity-90 flex items-center justify-center gap-2 shadow-xs"
            >
              <Upload className="w-4 h-4" />
              Importar planilha (.xlsx / .csv)
            </button>
            <button
              type="button"
              onClick={handleExportXlsx}
              className="w-full h-11 px-3.5 rounded-xl border border-[#E2E8F0] bg-white text-[#1E293B] font-semibold text-xs hover:bg-slate-50 flex items-center justify-center gap-2"
            >
              <FileSpreadsheet className="w-4 h-4 text-[#2563EB]" />
              Exportar planilha (.xlsx)
            </button>
          </div>
        </div>

        <button
          type="button"
          onClick={() => setTab('PERFIL')}
          className="flex items-center gap-3 p-2.5 rounded-xl hover:bg-[#F8FAFC] border border-transparent hover:border-[#E2E8F0] text-left"
        >
          <div className="w-9 h-9 rounded-full bg-[#E9EFF8] text-[#2563EB] font-extrabold text-xs flex items-center justify-center shrink-0">
            {userInitials(profile)}
          </div>
          <div className="min-w-0">
            <p className="text-xs font-bold text-[#1E293B] truncate">
              {profile.fullName || 'Colaborador'}
            </p>
            <p className="text-[11px] text-[#475569] truncate">{profile.email}</p>
          </div>
        </button>
      </aside>

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Topbar */}
        <header className="sticky top-0 z-30 bg-[#F8FAFC]/90 backdrop-blur-md border-b border-[#E2E8F0] px-4 sm:px-6 lg:px-8 h-16 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="lg:hidden w-9 h-9 rounded-xl bg-[#2563EB] flex items-center justify-center text-white shrink-0">
              <Clock className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <h2 className="text-base sm:text-lg font-extrabold text-[#1E293B] truncate">
                <span className="lg:hidden">ControlePontoHC · </span>
                {currentTabInfo.subtitle}
              </h2>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {tab === 'PONTO' && (
              <button
                type="button"
                onClick={handleExportXlsx}
                className="h-10 px-3.5 rounded-full bg-blue-50 dark:bg-blue-950/60 text-[#2563EB] dark:text-[#60A5FA] border border-blue-200 dark:border-blue-900/70 text-xs font-bold hover:bg-blue-100 dark:hover:bg-blue-900/50 flex items-center gap-1.5"
              >
                <FileSpreadsheet className="w-4 h-4" />
                <span>Exportar .xlsx</span>
              </button>
            )}
            <button
              type="button"
              onClick={onToggleTheme}
              title={theme === 'dark' ? 'Mudar para tema claro' : 'Mudar para tema escuro'}
              aria-label={theme === 'dark' ? 'Mudar para tema claro' : 'Mudar para tema escuro'}
              className="h-10 px-3 rounded-full border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#111827] text-[#475569] dark:text-[#CBD5E1] text-xs font-semibold hover:bg-slate-50 dark:hover:bg-[#1E293B] flex items-center gap-1.5 transition-colors"
            >
              {theme === 'dark' ? <Sun className="w-4 h-4 text-amber-400" /> : <Moon className="w-4 h-4" />}
              <span className="hidden sm:inline">{theme === 'dark' ? 'Claro' : 'Escuro'}</span>
            </button>
          </div>
        </header>

        {/* Pending Offline/Error Sync Highlight Banner */}
        {pendingCount > 0 && (
          <div className="px-4 sm:px-6 lg:px-8 pt-4">
            <div
              className={`rounded-2xl p-4 border-2 flex flex-col sm:flex-row sm:items-center justify-between gap-3 shadow-sm ${
                isOnline
                  ? 'bg-blue-50 border-[#EA580C] text-[#1E293B]'
                  : 'bg-amber-50 border-amber-500 text-amber-950'
              }`}
            >
              <div className="flex items-start gap-3">
                {isOnline ? (
                  <RefreshCw className="w-5 h-5 text-[#2563EB] shrink-0 mt-0.5" />
                ) : (
                  <AlertTriangle className="w-5 h-5 text-amber-700 shrink-0 mt-0.5" />
                )}
                <div>
                  <p className="text-sm font-bold">
                    {isOnline
                      ? 'Conexão disponível — enviar alterações'
                      : 'Sem internet · Salvo na memória local'}
                  </p>
                  <p className="text-xs opacity-90">
                    {isOnline
                      ? `${pendingCount} alteração(ões) guardada(s) aguardando envio.`
                      : `${pendingCount} alteração(ões) salva(s) localmente. Quando a internet voltar, toque ao lado para enviar.`}
                  </p>
                </div>
              </div>
              <button
                type="button"
                disabled={isSyncing}
                onClick={handlePushPending}
                className="h-11 px-4 rounded-xl bg-[#EA580C] text-black font-bold text-xs hover:opacity-90 flex items-center justify-center gap-2 shrink-0 disabled:opacity-60"
              >
                <RefreshCw className={`w-4 h-4 ${isSyncing ? 'animate-spin' : ''}`} />
                {isSyncing
                  ? 'Enviando alterações…'
                  : isOnline
                    ? 'Enviar alterações agora'
                    : 'Tentar enviar agora'}
              </button>
            </div>
          </div>
        )}

        {/* Active Tab Page */}
        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-6xl w-full mx-auto">
          {tab === 'PONTO' && (
            <PontoPage
              year={selectedYear}
              monthNum={selectedMonth}
              monthRecord={monthRecord}
              defaults={defaults}
              vacations={vacations.periods}
              monthSummary={monthSummary}
              currentCycle={currentCycle}
              onPreviousMonth={() => {
                const m = selectedMonth === 1 ? 12 : selectedMonth - 1
                const y = selectedMonth === 1 ? selectedYear - 1 : selectedYear
                switchMonth(y, m)
              }}
              onNextMonth={() => {
                const m = selectedMonth === 12 ? 1 : selectedMonth + 1
                const y = selectedMonth === 12 ? selectedYear + 1 : selectedYear
                switchMonth(y, m)
              }}
              onJumpCurrentMonth={() => {
                const t = new Date()
                switchMonth(t.getFullYear(), t.getMonth() + 1)
              }}
              onPunchNow={handlePunchNow}
              onUpdateDay={handleUpdateDay}
              onMoveHoliday={handleMoveHoliday}
              onFillWeekdays={handleFillWeekdays}
            />
          )}

          {tab === 'HORAS_EXTRAS' && (
            <HorasExtrasPage
              yearSummary={yearSummary}
              currentCycle={currentCycle}
              yearCycles={yearCycles}
              onSelectYear={(newY) => {
                setOvertimeYear(newY)
                setYearMonths(pontoRepo.loadYearLocal(profile.id, newY))
                setMonthsByYear((prev) => {
                  const next = new Map(prev)
                  next.set(newY, pontoRepo.loadYearLocal(profile.id, newY))
                  next.set(newY + 1, pontoRepo.loadYearLocal(profile.id, newY + 1))
                  return next
                })
              }}
              onOpenMonth={(y, m) => {
                switchMonth(y, m)
                setTab('PONTO')
              }}
            />
          )}

          {tab === 'FERIAS' && (
            <FeriasPage
              vacations={vacations}
              onSavePeriod={(period) => {
                const nextPeriods = [
                  ...vacations.periods.filter((p) => p.id !== period.id),
                  period
                ].sort((a, b) => a.startDate.localeCompare(b.startDate))
                const nextCfg = { ...vacations, periods: nextPeriods }
                saveAndTrySyncVacations(nextCfg)
                refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
                showToast('Período de férias salvo.')
              }}
              onDeletePeriod={(id) => {
                const nextCfg = {
                  ...vacations,
                  periods: vacations.periods.filter((p) => p.id !== id)
                }
                saveAndTrySyncVacations(nextCfg)
                refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
                showToast('Período de férias removido.')
              }}
              onUpdateAllowance={(days) => {
                const nextCfg = { ...vacations, annualAllowanceDays: days }
                saveAndTrySyncVacations(nextCfg)
                refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
                showToast(`Saldo anual de férias atualizado para ${days} dias.`)
              }}
            />
          )}

          {tab === 'PERFIL' && (
            <PerfilPage
              profile={profile}
              defaults={defaults}
              selectedYear={selectedYear}
              yearMonths={yearMonths}
              currentMonthRecord={monthRecord}
              onUpdateProfile={handleUpdateProfile}
              onChangePassword={handleChangePassword}
              onSaveDefaults={(newDef) => {
                saveAndTrySyncDefaults(newDef)
                refreshFromLocal(profile.id, selectedYear, selectedMonth, overtimeYear)
                showToast('Horários padrão salvos.')
              }}
              onRemoveHoliday={handleRemoveHoliday}
              onRestoreHoliday={handleRestoreHoliday}
              onMoveHoliday={handleMoveHoliday}
              onSignOut={handleSignOut}
            />
          )}
        </main>

        {/* Mobile Floating Action Button on Ponto tab */}
        {tab === 'PONTO' && (
          <button
            type="button"
            onClick={() => setShowFabMenu(true)}
            aria-label="Ações rápidas"
            className="lg:hidden fixed right-4 bottom-20 z-30 w-14 h-14 rounded-2xl bg-[#EA580C] text-black shadow-lg flex items-center justify-center hover:opacity-95"
          >
            <Plus className="w-6 h-6" />
          </button>
        )}

        {/* Mobile Bottom Navigation */}
        <nav
          className="lg:hidden fixed bottom-0 inset-x-0 z-30 bg-white border-t border-[#E2E8F0] grid grid-cols-4 h-16"
          aria-label="Navegação inferior"
        >
          {navItems.map((item) => {
            const Icon = item.icon
            const active = tab === item.id
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setTab(item.id)}
                className={`flex flex-col items-center justify-center gap-0.5 text-[11px] font-semibold ${
                  active ? 'text-[#2563EB]' : 'text-[#475569]'
                }`}
              >
                <Icon className="w-5 h-5" />
                <span>{item.label}</span>
              </button>
            )
          })}
        </nav>
      </div>

      {/* Quick Actions Modal / Sheet */}
      {showFabMenu && (
        <div
          className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4"
          onClick={() => setShowFabMenu(false)}
        >
          <div
            className="bg-white rounded-t-3xl sm:rounded-2xl max-w-md w-full p-6 space-y-3 shadow-xl border border-[#E2E8F0]"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">Ações rápidas</h3>
              <button
                type="button"
                onClick={() => setShowFabMenu(false)}
                className="w-9 h-9 rounded-lg flex items-center justify-center text-[#475569] hover:bg-slate-100"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <button
              type="button"
              onClick={() => {
                setShowFabMenu(false)
                fileInputRef.current?.click()
              }}
              className="w-full p-4 rounded-2xl bg-blue-50/75 border border-blue-200 flex items-center gap-3 text-left hover:bg-blue-100/70"
            >
              <div className="w-10 h-10 rounded-xl bg-[#2563EB] text-white flex items-center justify-center shrink-0">
                <FileSpreadsheet className="w-5 h-5" />
              </div>
              <div>
                <p className="text-sm font-bold text-[#1E293B]">
                  Importar planilha de horas (.xlsx)
                </p>
                <p className="text-xs text-[#475569]">
                  Preenche o mês automaticamente (aceita qualquer nome de arquivo)
                </p>
              </div>
            </button>

            <button
              type="button"
              onClick={() => {
                setShowFabMenu(false)
                fileInputRef.current?.click()
              }}
              className="w-full p-4 rounded-2xl bg-[#F8FAFC] border border-[#E2E8F0] flex items-center gap-3 text-left hover:bg-slate-100"
            >
              <div className="w-10 h-10 rounded-xl bg-[#EA580C] text-black flex items-center justify-center shrink-0">
                <Upload className="w-5 h-5" />
              </div>
              <div>
                <p className="text-sm font-bold text-[#1E293B]">
                  Importar planilha da catraca (.csv)
                </p>
                <p className="text-xs text-[#475569]">
                  Lê a 1ª entrada e a última saída de cada dia automaticamente
                </p>
              </div>
            </button>
          </div>
        </div>
      )}

      {/* Hours XLSX Import Preview Modal */}
      {xlsxPreview && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-md w-full max-h-[90vh] overflow-y-auto p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <div className="flex items-center gap-3">
              <div className="w-11 h-11 rounded-xl bg-blue-50 text-[#2563EB] flex items-center justify-center shrink-0">
                <FileSpreadsheet className="w-5 h-5" />
              </div>
              <div className="min-w-0">
                <h3 className="text-base font-bold">Importar planilha de horas (.xlsx)</h3>
                <p className="text-xs text-[#475569] truncate">{xlsxPreview.fileName}</p>
              </div>
            </div>

            <div className="p-3.5 rounded-xl bg-[#F8FAFC] border border-[#E2E8F0] space-y-1 text-xs">
              <p className="font-bold text-[#2563EB] tabular-nums">
                {xlsxPreview.totalDaysCount} dia(s) · {xlsxPreview.months.length} mês(es)
              </p>
              <p className="text-[#475569] tabular-nums">
                Meses:{' '}
                {xlsxPreview.months.map((m) => `${pad2(m.month)}/${m.year}`).join(', ')}
              </p>
              <p className="text-[#475569] tabular-nums">
                {xlsxPreview.workedDaysCount} dia(s) com batida · {xlsxPreview.excusedOrHolidayCount}{' '}
                abono/feriado
              </p>
            </div>

            <div className="space-y-1.5 text-xs">
              {xlsxPreview.months
                .flatMap((m) => m.days.map((d) => ({ month: m.month, year: m.year, d })))
                .slice(0, 6)
                .map(({ month, year, d }) => (
                  <div
                    key={`${year}-${month}-${d.day}`}
                    className="flex justify-between gap-2 tabular-nums"
                  >
                    <span className="font-bold text-[#1E293B]">
                      {pad2(d.day)}/{pad2(month)}
                    </span>
                    <span className="text-[#475569] truncate">
                      {d.entrada || d.saida
                        ? `${d.entrada || '--:--'} → ${d.saida || '--:--'}`
                        : d.observacao || d.type}
                    </span>
                  </div>
                ))}
              {xlsxPreview.totalDaysCount > 6 && (
                <p className="text-[#475569] pt-1">
                  + {xlsxPreview.totalDaysCount - 6} dia(s) adicionais
                </p>
              )}
            </div>

            <label className="flex items-center gap-2.5 text-xs text-[#1E293B] cursor-pointer pt-1">
              <input
                type="checkbox"
                checked={xlsxOverwriteExisting}
                onChange={(e) => setXlsxOverwriteExisting(e.target.checked)}
                className="w-4 h-4 accent-[#2563EB]"
              />
              <span>Sobrescrever dias já preenchidos</span>
            </label>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setXlsxPreview(null)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={handleConfirmXlsxImport}
                className="px-4 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold hover:bg-blue-700"
              >
                Importar {xlsxPreview.totalDaysCount} dias
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Turnstile CSV Import Preview Modal */}
      {csvPreview && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-md w-full max-h-[90vh] overflow-y-auto p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <div className="flex items-center gap-3">
              <div className="w-11 h-11 rounded-xl bg-blue-50 text-[#2563EB] flex items-center justify-center shrink-0">
                <Upload className="w-5 h-5" />
              </div>
              <div className="min-w-0">
                <h3 className="text-base font-bold">Importar relatório da catraca</h3>
                <p className="text-xs text-[#475569] truncate">{csvPreview.fileName}</p>
              </div>
            </div>

            <div className="p-3.5 rounded-xl bg-[#F8FAFC] border border-[#E2E8F0] space-y-1 text-xs">
              <p className="font-bold text-[#2563EB] tabular-nums">
                {csvPreview.days.length} dia(s) · {csvPreview.affectedMonths.length} mês(es) ·{' '}
                {csvPreview.totalEventsRead} leituras
              </p>
              {csvPreview.startDate && csvPreview.endDate && (
                <p className="text-[#475569] tabular-nums">
                  Período: {fmtBrDate(csvPreview.startDate)} a {fmtBrDate(csvPreview.endDate)}
                </p>
              )}
              {csvPreview.filteredByCpf && (
                <p className="text-emerald-700 font-semibold">
                  Filtrado automaticamente pelo CPF do seu perfil.
                </p>
              )}
            </div>

            <div className="space-y-1.5 text-xs">
              {csvPreview.days.slice(0, 6).map((d) => (
                <div key={d.date} className="flex justify-between tabular-nums">
                  <span className="font-bold text-[#1E293B]">{fmtBrDate(d.date).slice(0, 5)}</span>
                  <span className="text-[#475569]">
                    {d.firstEntry || '--:--'} → {d.lastExit || '--:--'}
                  </span>
                </div>
              ))}
              {csvPreview.days.length > 6 && (
                <p className="text-[#475569] pt-1">
                  + {csvPreview.days.length - 6} dia(s) adicionais
                </p>
              )}
            </div>

            <div className="space-y-2 pt-1">
              <label className="flex items-center gap-2.5 text-xs text-[#1E293B] cursor-pointer">
                <input
                  type="checkbox"
                  checked={includeDefaultLunch}
                  onChange={(e) => setIncludeDefaultLunch(e.target.checked)}
                  className="w-4 h-4 accent-[#2563EB]"
                />
                <span>
                  Incluir almoço padrão ({defaults.almocoInicio} – {defaults.almocoFim})
                </span>
              </label>

              <label className="flex items-center gap-2.5 text-xs text-[#1E293B] cursor-pointer">
                <input
                  type="checkbox"
                  checked={overwriteExisting}
                  onChange={(e) => setOverwriteExisting(e.target.checked)}
                  className="w-4 h-4 accent-[#2563EB]"
                />
                <span>Sobrescrever dias já preenchidos</span>
              </label>
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setCsvPreview(null)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={handleConfirmTurnstileImport}
                className="px-4 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold hover:bg-blue-700"
              >
                Importar {csvPreview.days.length} dias
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Missing CPF Warning Modal */}
      {showMissingCpfModal && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="missing-cpf-title"
          className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4"
        >
          <div className="bg-white dark:bg-[#1E293B] border border-[#E2E8F0] dark:border-[#334155] rounded-2xl max-w-md w-full p-5 shadow-xl space-y-4">
            <div className="flex items-start gap-3">
              <div className="w-10 h-10 rounded-xl bg-amber-100 dark:bg-amber-950/60 text-amber-600 dark:text-amber-400 flex items-center justify-center shrink-0">
                <AlertTriangle className="w-5 h-5" />
              </div>
              <div className="space-y-1">
                <h3 id="missing-cpf-title" className="text-base font-bold text-[#1E293B] dark:text-[#F8FAFC]">
                  CPF não cadastrado
                </h3>
                <p className="text-xs leading-relaxed text-[#475569] dark:text-[#94A3B8]">
                  Você ainda não tem um CPF salvo no perfil. A planilha será gerada com o campo CPF em branco —
                  lembre-se de preenchê-lo manualmente antes de enviar, ou salve seu CPF na aba{' '}
                  <strong className="text-[#1E293B] dark:text-[#F8FAFC]">Perfil</strong> para preenchimento automático.
                </p>
              </div>
            </div>

            <div className="flex flex-wrap justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setShowMissingCpfModal(false)}
                className="px-3.5 min-h-[44px] rounded-xl text-xs font-semibold text-[#475569] dark:text-[#94A3B8] hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={() => {
                  setShowMissingCpfModal(false)
                  setTab('PERFIL')
                }}
                className="px-3.5 min-h-[44px] rounded-xl border border-[#CBD5E1] dark:border-[#475569] text-xs font-semibold text-[#1E293B] dark:text-[#F8FAFC] hover:bg-slate-50 dark:hover:bg-slate-800"
              >
                Ir para Perfil
              </button>
              <button
                type="button"
                onClick={() => {
                  setShowMissingCpfModal(false)
                  void performExportXlsx()
                }}
                className="px-4 min-h-[44px] rounded-xl bg-[#2563EB] text-white text-xs font-bold hover:bg-blue-700"
              >
                Exportar mesmo assim
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Toast Notification */}
      {toastMsg && (
        <div
          role="status"
          className="fixed bottom-20 lg:bottom-6 left-1/2 -translate-x-1/2 z-50 bg-[#1E293B] dark:bg-[#0F172A] dark:border dark:border-[#334155] text-white text-xs sm:text-sm font-semibold px-4 py-3 rounded-xl shadow-lg max-w-md w-[90%] sm:w-auto flex items-center justify-between gap-3"
        >
          <span>{toastMsg}</span>
          <button
            type="button"
            onClick={() => setToastMsg(null)}
            className="text-slate-300 hover:text-white"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}
    </div>
  )
}
