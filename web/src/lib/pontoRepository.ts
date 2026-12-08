import { supabase } from './supabase'
import {
  ALL_VACATION_STATUSES,
  CloudDayTypeCodec,
  DEFAULT_TIMES,
  DEFAULT_VACATION_CONFIG,
  type DayRecord,
  type DefaultTimes,
  type MonthRecord,
  type PendingSyncQueue,
  type UserProfile,
  type VacationConfig,
  type VacationPeriod,
  type VacationStatus
} from './models'
import { pad2 } from './timeUtils'

export type CloudSyncStatus = 'SUCCESS' | 'TABLES_NOT_CREATED' | 'FAILED'

interface ProfileRow {
  id: string
  full_name: string
  cpf: string
  email: string
  default_entrada: string
  default_almoco_inicio: string
  default_almoco_fim: string
  default_saida: string
  annual_vacation_days: number
}

interface TimeRecordRow {
  id: string
  user_id: string
  year: number
  month: number
  day: number
  entrada: string | null
  almoco_inicio: string | null
  almoco_fim: string | null
  saida: string | null
  day_type: string
  observacao: string
}

interface VacationRow {
  id: string
  user_id: string
  start_date: string
  end_date: string
  sell_days: number
  status: string
  notes: string
}

function monthKey(year: number, month: number): string {
  return `${year}-${pad2(month)}`
}

function safeKey(userId: string, suffix: string): string {
  const clean = (userId || 'local').replace(/[^a-zA-Z0-9_-]/g, '_')
  return `cp_hc_${clean}_${suffix}`
}

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key)
    if (!raw) return fallback
    return JSON.parse(raw) as T
  } catch {
    return fallback
  }
}

function writeJson(key: string, value: unknown): void {
  try {
    window.localStorage.setItem(key, JSON.stringify(value))
  } catch {
    // ignore storage quota errors gracefully
  }
}

function removeKey(key: string): void {
  try {
    window.localStorage.removeItem(key)
  } catch {
    // ignore
  }
}

function isMissingTableError(err: unknown): boolean {
  const msg = err instanceof Error ? err.message : String(err ?? '')
  return (
    msg.includes('404') ||
    msg.includes('PGRST205') ||
    msg.toLowerCase().includes('could not find the table')
  )
}

export class WebPontoRepository {
  lastSyncError: string | null = null
  private cloudTablesUnavailable = false

  loadMonthLocal(userId: string, year: number, month: number): MonthRecord {
    const stored = readJson<MonthRecord | null>(safeKey(userId, `m_${monthKey(year, month)}`), null)
    if (!stored || !Array.isArray(stored.days)) {
      return { year, month, days: [] }
    }
    return { year, month, days: stored.days }
  }

  loadYearLocal(userId: string, year: number): Map<number, MonthRecord> {
    const map = new Map<number, MonthRecord>()
    for (let m = 1; m <= 12; m++) {
      map.set(m, this.loadMonthLocal(userId, year, m))
    }
    return map
  }

  loadDefaultsLocal(userId: string): DefaultTimes {
    return readJson<DefaultTimes>(safeKey(userId, 'defaults'), DEFAULT_TIMES)
  }

  loadVacationsLocal(userId: string): VacationConfig {
    const cfg = readJson<VacationConfig | null>(safeKey(userId, 'vacations'), null)
    if (!cfg || !Array.isArray(cfg.periods)) return DEFAULT_VACATION_CONFIG
    return {
      annualAllowanceDays: Number(cfg.annualAllowanceDays) || 30,
      periods: cfg.periods
    }
  }

  loadPendingQueue(userId: string): PendingSyncQueue {
    if (!userId) return { pendingMonths: [], pendingVacations: false, pendingDefaults: false }
    const q = readJson<PendingSyncQueue | null>(safeKey(userId, 'pending_sync'), null)
    if (!q) return { pendingMonths: [], pendingVacations: false, pendingDefaults: false }
    return {
      pendingMonths: Array.isArray(q.pendingMonths) ? q.pendingMonths : [],
      pendingVacations: Boolean(q.pendingVacations),
      pendingDefaults: Boolean(q.pendingDefaults)
    }
  }

  private writePendingQueue(userId: string, queue: PendingSyncQueue): void {
    if (!userId) return
    const key = safeKey(userId, 'pending_sync')
    if (queue.pendingMonths.length === 0 && !queue.pendingVacations && !queue.pendingDefaults) {
      removeKey(key)
    } else {
      writeJson(key, queue)
    }
  }

  saveMonthLocal(userId: string, month: MonthRecord): PendingSyncQueue {
    const sorted: MonthRecord = {
      year: month.year,
      month: month.month,
      days: [...month.days].sort((a, b) => a.day - b.day)
    }
    writeJson(safeKey(userId, `m_${monthKey(month.year, month.month)}`), sorted)
    const queue = this.loadPendingQueue(userId)
    const key = monthKey(month.year, month.month)
    const updated: PendingSyncQueue = {
      ...queue,
      pendingMonths: queue.pendingMonths.includes(key)
        ? queue.pendingMonths
        : [...queue.pendingMonths, key]
    }
    this.writePendingQueue(userId, updated)
    return updated
  }

  saveDefaultsLocal(userId: string, defaults: DefaultTimes): PendingSyncQueue {
    writeJson(safeKey(userId, 'defaults'), defaults)
    const queue = this.loadPendingQueue(userId)
    const updated: PendingSyncQueue = { ...queue, pendingDefaults: true }
    this.writePendingQueue(userId, updated)
    return updated
  }

  saveVacationsLocal(userId: string, config: VacationConfig): PendingSyncQueue {
    writeJson(safeKey(userId, 'vacations'), config)
    const queue = this.loadPendingQueue(userId)
    const updated: PendingSyncQueue = { ...queue, pendingVacations: true }
    this.writePendingQueue(userId, updated)
    return updated
  }

  async pushMonthToCloud(userId: string, year: number, monthNum: number): Promise<CloudSyncStatus> {
    if (!userId) return 'FAILED'
    if (this.cloudTablesUnavailable) return 'TABLES_NOT_CREATED'

    const month = this.loadMonthLocal(userId, year, monthNum)
    try {
      if (month.days.length === 0) {
        const { error } = await supabase
          .from('time_records')
          .delete()
          .eq('user_id', userId)
          .eq('year', year)
          .eq('month', monthNum)
        if (error) throw error
      } else {
        const rows: TimeRecordRow[] = month.days.map((d) => ({
          id: `${userId}_${year}_${monthNum}_${d.day}`,
          user_id: userId,
          year,
          month: monthNum,
          day: d.day,
          entrada: d.entrada ?? null,
          almoco_inicio: d.almocoInicio ?? null,
          almoco_fim: d.almocoFim ?? null,
          saida: d.saida ?? null,
          day_type: CloudDayTypeCodec.encode(d.type, Boolean(d.ignoreAutoHoliday)),
          observacao: d.observacao ?? ''
        }))

        const { error: upsertErr } = await supabase.from('time_records').upsert(rows)
        if (upsertErr) throw upsertErr

        const { data: remoteRows, error: selectErr } = await supabase
          .from('time_records')
          .select('day')
          .eq('user_id', userId)
          .eq('year', year)
          .eq('month', monthNum)
        if (selectErr) throw selectErr

        const localDaySet = new Set(month.days.map((d) => d.day))
        const staleDays = (remoteRows || []).map((r) => Number(r.day)).filter((d) => !localDaySet.has(d))
        if (staleDays.length > 0) {
          const { error: delErr } = await supabase
            .from('time_records')
            .delete()
            .eq('user_id', userId)
            .eq('year', year)
            .eq('month', monthNum)
            .in('day', staleDays)
          if (delErr) throw delErr
        }
      }

      this.lastSyncError = null
      const q = this.loadPendingQueue(userId)
      this.writePendingQueue(userId, {
        ...q,
        pendingMonths: q.pendingMonths.filter((k) => k !== monthKey(year, monthNum))
      })
      return 'SUCCESS'
    } catch (err) {
      this.lastSyncError = err instanceof Error ? err.message : String(err)
      if (isMissingTableError(err)) {
        this.cloudTablesUnavailable = true
        return 'TABLES_NOT_CREATED'
      }
      return 'FAILED'
    }
  }

  async pushVacationsToCloud(userId: string): Promise<CloudSyncStatus> {
    if (!userId) return 'FAILED'
    if (this.cloudTablesUnavailable) return 'TABLES_NOT_CREATED'

    const config = this.loadVacationsLocal(userId)
    try {
      if (config.periods.length === 0) {
        const { error } = await supabase.from('vacations').delete().eq('user_id', userId)
        if (error) throw error
      } else {
        const rows: VacationRow[] = config.periods.map((p) => ({
          id: p.id,
          user_id: userId,
          start_date: p.startDate,
          end_date: p.endDate,
          sell_days: p.sellDays ?? 0,
          status: p.status,
          notes: p.notes ?? ''
        }))
        const { error: upsertErr } = await supabase.from('vacations').upsert(rows)
        if (upsertErr) throw upsertErr

        const { data: remoteRows, error: selectErr } = await supabase
          .from('vacations')
          .select('id')
          .eq('user_id', userId)
        if (selectErr) throw selectErr

        const localIds = new Set(config.periods.map((p) => p.id))
        const staleIds = (remoteRows || []).map((r) => String(r.id)).filter((id) => !localIds.has(id))
        if (staleIds.length > 0) {
          const { error: delErr } = await supabase
            .from('vacations')
            .delete()
            .eq('user_id', userId)
            .in('id', staleIds)
          if (delErr) throw delErr
        }
      }

      await supabase
        .from('profiles')
        .update({ annual_vacation_days: config.annualAllowanceDays })
        .eq('id', userId)

      this.lastSyncError = null
      const q = this.loadPendingQueue(userId)
      this.writePendingQueue(userId, { ...q, pendingVacations: false })
      return 'SUCCESS'
    } catch (err) {
      this.lastSyncError = err instanceof Error ? err.message : String(err)
      if (isMissingTableError(err)) {
        this.cloudTablesUnavailable = true
        return 'TABLES_NOT_CREATED'
      }
      return 'FAILED'
    }
  }

  async pushDefaultsToCloud(userId: string): Promise<CloudSyncStatus> {
    if (!userId) return 'FAILED'
    if (this.cloudTablesUnavailable) return 'TABLES_NOT_CREATED'

    const defaults = this.loadDefaultsLocal(userId)
    try {
      const { error } = await supabase
        .from('profiles')
        .update({
          default_entrada: defaults.entrada,
          default_almoco_inicio: defaults.almocoInicio,
          default_almoco_fim: defaults.almocoFim,
          default_saida: defaults.saida
        })
        .eq('id', userId)
      if (error) throw error

      this.lastSyncError = null
      const q = this.loadPendingQueue(userId)
      this.writePendingQueue(userId, { ...q, pendingDefaults: false })
      return 'SUCCESS'
    } catch (err) {
      this.lastSyncError = err instanceof Error ? err.message : String(err)
      if (isMissingTableError(err)) {
        this.cloudTablesUnavailable = true
        return 'TABLES_NOT_CREATED'
      }
      return 'FAILED'
    }
  }

  async pushAllPendingToCloud(userId: string): Promise<CloudSyncStatus> {
    if (!userId) return 'FAILED'
    this.cloudTablesUnavailable = false
    const pending = this.loadPendingQueue(userId)
    let sawMissingTables = false

    for (const key of [...pending.pendingMonths]) {
      const [yStr, mStr] = key.split('-')
      const y = Number(yStr)
      const m = Number(mStr)
      if (!Number.isFinite(y) || !Number.isFinite(m)) continue
      const st = await this.pushMonthToCloud(userId, y, m)
      if (st === 'TABLES_NOT_CREATED') sawMissingTables = true
    }

    if (pending.pendingVacations) {
      const st = await this.pushVacationsToCloud(userId)
      if (st === 'TABLES_NOT_CREATED') sawMissingTables = true
    }

    if (pending.pendingDefaults) {
      const st = await this.pushDefaultsToCloud(userId)
      if (st === 'TABLES_NOT_CREATED') sawMissingTables = true
    }

    const remaining = this.loadPendingQueue(userId)
    if (remaining.pendingMonths.length === 0 && !remaining.pendingVacations && !remaining.pendingDefaults) {
      return 'SUCCESS'
    }
    if (sawMissingTables || this.cloudTablesUnavailable) return 'TABLES_NOT_CREATED'
    return 'FAILED'
  }

  async pullFromCloud(userId: string, year: number, forceRetry = false): Promise<CloudSyncStatus> {
    if (!userId) return 'FAILED'
    if (forceRetry) this.cloudTablesUnavailable = false
    if (this.cloudTablesUnavailable) return 'TABLES_NOT_CREATED'

    const pending = this.loadPendingQueue(userId)
    let missingTables = false
    let recordsOk = false
    let vacationsOk = false

    try {
      const { data: remoteRows, error } = await supabase
        .from('time_records')
        .select('*')
        .eq('user_id', userId)
        .eq('year', year)
      if (error) throw error

      const grouped = new Map<number, TimeRecordRow[]>()
      for (const r of (remoteRows || []) as TimeRecordRow[]) {
        const list = grouped.get(r.month)
        if (list) list.push(r)
        else grouped.set(r.month, [r])
      }

      for (let m = 1; m <= 12; m++) {
        if (pending.pendingMonths.includes(monthKey(year, m))) continue
        const rows = grouped.get(m) || []
        const days: DayRecord[] = rows
          .map((r) => {
            const { type, ignoreAutoHoliday } = CloudDayTypeCodec.decode(r.day_type)
            return {
              day: r.day,
              entrada: r.entrada ?? null,
              almocoInicio: r.almoco_inicio ?? null,
              almocoFim: r.almoco_fim ?? null,
              saida: r.saida ?? null,
              observacao: r.observacao ?? '',
              type,
              ignoreAutoHoliday
            }
          })
          .sort((a, b) => a.day - b.day)

        writeJson(safeKey(userId, `m_${monthKey(year, m)}`), { year, month: m, days })
      }
      recordsOk = true
    } catch (err) {
      if (isMissingTableError(err)) missingTables = true
    }

    if (!missingTables && !pending.pendingVacations) {
      try {
        const { data: remoteVac, error } = await supabase
          .from('vacations')
          .select('*')
          .eq('user_id', userId)
        if (error) throw error

        const localCfg = this.loadVacationsLocal(userId)
        const periods: VacationPeriod[] = ((remoteVac || []) as VacationRow[])
          .map((r) => ({
            id: r.id,
            startDate: r.start_date,
            endDate: r.end_date,
            sellDays: Number(r.sell_days) || 0,
            status: (ALL_VACATION_STATUSES.includes(r.status as VacationStatus)
              ? r.status
              : 'PLANEJADA') as VacationStatus,
            notes: r.notes ?? ''
          }))
          .sort((a, b) => a.startDate.localeCompare(b.startDate))

        writeJson(safeKey(userId, 'vacations'), { ...localCfg, periods })
        vacationsOk = true
      } catch (err) {
        if (isMissingTableError(err)) missingTables = true
      }
    }

    if (!missingTables && (!pending.pendingDefaults || !pending.pendingVacations)) {
      try {
        const { data: prof, error } = await supabase
          .from('profiles')
          .select('*')
          .eq('id', userId)
          .maybeSingle()
        if (error) throw error

        if (prof) {
          const p = prof as ProfileRow
          if (!pending.pendingDefaults) {
            writeJson(safeKey(userId, 'defaults'), {
              entrada: p.default_entrada || DEFAULT_TIMES.entrada,
              almocoInicio: p.default_almoco_inicio || DEFAULT_TIMES.almocoInicio,
              almocoFim: p.default_almoco_fim || DEFAULT_TIMES.almocoFim,
              saida: p.default_saida || DEFAULT_TIMES.saida
            })
          }
          if (!pending.pendingVacations) {
            const localCfg = this.loadVacationsLocal(userId)
            const allowance = Number(p.annual_vacation_days) || 30
            if (localCfg.annualAllowanceDays !== allowance) {
              writeJson(safeKey(userId, 'vacations'), {
                ...localCfg,
                annualAllowanceDays: allowance
              })
            }
          }
        }
      } catch (err) {
        if (isMissingTableError(err)) missingTables = true
      }
    }

    if (missingTables) {
      this.cloudTablesUnavailable = true
      return 'TABLES_NOT_CREATED'
    }
    return recordsOk || vacationsOk ? 'SUCCESS' : 'FAILED'
  }

  async loadCurrentProfile(): Promise<UserProfile | null> {
    const { data } = await supabase.auth.getUser()
    const user = data.user
    if (!user) return null

    const meta = (user.user_metadata || {}) as Record<string, string | undefined>
    const appMeta = (user.app_metadata || {}) as Record<string, string | undefined>
    const metaName = meta.full_name || meta.name || ''
    const metaCpf = meta.cpf || ''
    const provider = appMeta.provider || 'email'

    let remote: ProfileRow | null = null
    try {
      const { data: row } = await supabase
        .from('profiles')
        .select('*')
        .eq('id', user.id)
        .maybeSingle()
      remote = (row as ProfileRow | null) ?? null
    } catch {
      remote = null
    }

    const profile: UserProfile = {
      id: user.id,
      fullName: (remote?.full_name || '').trim() || metaName || '',
      cpf: (remote?.cpf || '').trim() || metaCpf || '',
      email: user.email || remote?.email || '',
      provider
    }

    if (!remote && (profile.fullName || profile.email)) {
      await this.upsertProfileToCloud(profile, DEFAULT_TIMES, 30)
    }

    return profile
  }

  async upsertProfileToCloud(
    profile: UserProfile,
    defaults: DefaultTimes,
    annualVacationDays: number
  ): Promise<void> {
    if (!profile.id) return
    await supabase.from('profiles').upsert({
      id: profile.id,
      full_name: profile.fullName,
      cpf: profile.cpf,
      email: profile.email,
      default_entrada: defaults.entrada,
      default_almoco_inicio: defaults.almocoInicio,
      default_almoco_fim: defaults.almocoFim,
      default_saida: defaults.saida,
      annual_vacation_days: annualVacationDays
    })
  }
}

export const pontoRepo = new WebPontoRepository()
