import { useEffect, useMemo, useState } from 'react'
import { Calendar, Check, IdCard, Lock, LogOut, Sliders, User, X } from 'lucide-react'
import { digitsOnlyCpf, formatCpf, isValidCpf, maskedCpfCursorOffset } from '../lib/cpfUtils'
import { HolidayScopeLabels, holidaysForYear } from '../lib/holidays'
import { userInitials, type DefaultTimes, type MonthRecord, type UserProfile } from '../lib/models'
import { expectedDailyMinutes, formatMinutesToHHmm, parseTimeMinutes } from '../lib/timeUtils'

interface EditableHolidayItem {
  date: string // YYYY-MM-DD
  name: string
  scopeLabel: string
  isAutomatic: boolean
  isRemoved: boolean
}

interface PerfilPageProps {
  profile: UserProfile
  defaults: DefaultTimes
  selectedYear: number
  yearMonths: Map<number, MonthRecord>
  currentMonthRecord: MonthRecord
  onUpdateProfile: (fullName: string, cpfDigits: string) => void
  onChangePassword: (newPass: string, confirmPass: string) => void
  onSaveDefaults: (defaults: DefaultTimes) => void
  onRemoveHoliday: (dateIso: string) => void
  onRestoreHoliday: (dateIso: string) => void
  onMoveHoliday: (fromDate: string, toDate: string, holidayName: string) => void
  onSignOut: () => void
}

function fmtBrDate(iso: string): string {
  const [y, m, d] = iso.split('-')
  return `${d}/${m}/${y}`
}

export function PerfilPage({
  profile,
  defaults,
  selectedYear,
  yearMonths,
  currentMonthRecord,
  onUpdateProfile,
  onChangePassword,
  onSaveDefaults,
  onRemoveHoliday,
  onRestoreHoliday,
  onMoveHoliday,
  onSignOut
}: PerfilPageProps) {
  const [fullName, setFullName] = useState(profile.fullName)
  const [cpfDigits, setCpfDigits] = useState(digitsOnlyCpf(profile.cpf))

  useEffect(() => {
    setFullName(profile.fullName)
    setCpfDigits(digitsOnlyCpf(profile.cpf))
  }, [profile])

  const [showDefaultsModal, setShowDefaultsModal] = useState(false)
  const [showHolidaysModal, setShowHolidaysModal] = useState(false)
  const [movingHoliday, setMovingHoliday] = useState<EditableHolidayItem | null>(null)
  const [moveTargetDate, setMoveTargetDate] = useState('')
  const [showPasswordModal, setShowPasswordModal] = useState(false)
  const [showSignOutConfirm, setShowSignOutConfirm] = useState(false)

  const [defEntr, setDefEntr] = useState(defaults.entrada)
  const [defAlmIni, setDefAlmIni] = useState(defaults.almocoInicio)
  const [defAlmFim, setDefAlmFim] = useState(defaults.almocoFim)
  const [defSaida, setDefSaida] = useState(defaults.saida)

  const [newPass, setNewPass] = useState('')
  const [confirmPass, setConfirmPass] = useState('')

  const formattedCpf = formatCpf(cpfDigits)
  const cpfError = cpfDigits.length > 0 && (cpfDigits.length < 11 || !isValidCpf(cpfDigits))
  const dailyTargetMin = expectedDailyMinutes(defaults)

  const yearHolidays = useMemo<EditableHolidayItem[]>(() => {
    const autoList = holidaysForYear(selectedYear)
    const autoDates = new Set(autoList.map((h) => h.date))

    function recordAt(monthNum: number, dayNum: number) {
      if (currentMonthRecord.year === selectedYear && currentMonthRecord.month === monthNum) {
        return currentMonthRecord.days.find((d) => d.day === dayNum)
      }
      return yearMonths.get(monthNum)?.days.find((d) => d.day === dayNum)
    }

    const items: EditableHolidayItem[] = autoList.map((h) => {
      const rec = recordAt(h.month, h.day)
      const isRemoved = Boolean(rec?.ignoreAutoHoliday) && rec?.type === 'NORMAL'
      const customName = rec?.observacao.trim() || h.name
      return {
        date: h.date,
        name: isRemoved ? h.name : customName,
        scopeLabel: HolidayScopeLabels[h.scope],
        isAutomatic: true,
        isRemoved
      }
    })

    for (let m = 1; m <= 12; m++) {
      const mRec =
        currentMonthRecord.year === selectedYear && currentMonthRecord.month === m
          ? currentMonthRecord
          : yearMonths.get(m)
      if (!mRec) continue
      for (const d of mRec.days) {
        if (d.type === 'FERIADO') {
          const iso = `${selectedYear}-${String(m).padStart(2, '0')}-${String(d.day).padStart(2, '0')}`
          if (!autoDates.has(iso)) {
            items.push({
              date: iso,
              name: d.observacao.trim() || 'Feriado personalizado',
              scopeLabel: 'Personalizado',
              isAutomatic: false,
              isRemoved: false
            })
          }
        }
      }
    }

    return items.sort((a, b) => a.date.localeCompare(b.date))
  }, [selectedYear, yearMonths, currentMonthRecord])

  const activeHolidaysCount = yearHolidays.filter((h) => !h.isRemoved).length

  function handleCpfChange(e: React.ChangeEvent<HTMLInputElement>) {
    const el = e.target
    const sel = el.selectionStart ?? el.value.length
    const digits = digitsOnlyCpf(el.value)
    const nextCursor = maskedCpfCursorOffset(el.value, sel)
    setCpfDigits(digits)
    requestAnimationFrame(() => {
      el.setSelectionRange(nextCursor, nextCursor)
    })
  }

  const probeEntr = parseTimeMinutes(defEntr)
  const probeAlmIni = parseTimeMinutes(defAlmIni)
  const probeAlmFim = parseTimeMinutes(defAlmFim)
  const probeSaida = parseTimeMinutes(defSaida)
  const probeTotal =
    probeEntr != null && probeSaida != null
      ? probeSaida - probeEntr - (probeAlmIni != null && probeAlmFim != null ? probeAlmFim - probeAlmIni : 0)
      : -1
  const defaultsInvalid = probeTotal <= 0 || probeTotal > 600

  return (
    <div className="space-y-5 pb-20 lg:pb-6 max-w-3xl">
      {/* Hero Profile Card */}
      <div className="hero-gradient text-white rounded-3xl p-6 shadow-md border border-white/20 flex items-center gap-4">
        <div className="w-16 h-16 rounded-full glass-panel flex items-center justify-center text-xl font-extrabold shrink-0">
          {userInitials(profile)}
        </div>
        <div className="min-w-0 space-y-1">
          <h2 className="text-xl font-bold truncate">
            {profile.fullName.trim() || 'Usuário ControlePontoHC'}
          </h2>
          {profile.email && <p className="text-xs text-blue-100 truncate">{profile.email}</p>}
          <span className="inline-block px-2.5 py-0.5 rounded-full glass-panel text-[11px] font-semibold">
            {profile.provider.toLowerCase() === 'google' ? 'Conta Google' : 'E-mail e Senha'}
          </span>
        </div>
      </div>

      {/* Personal Data Form */}
      <div className="bg-white border border-[#E2E8F0] rounded-3xl p-6 shadow-xs space-y-4">
        <h3 className="text-base font-bold text-[#1E293B]">Dados cadastrais</h3>

        <div>
          <label className="block text-xs font-semibold text-[#475569] mb-1.5">Nome completo</label>
          <div className="relative">
            <User className="w-4 h-4 text-[#475569] absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              className="w-full h-11 pl-10 pr-3.5 rounded-xl border border-[#E2E8F0] text-sm focus:border-[#2563EB] focus:outline-none"
            />
          </div>
        </div>

        <div>
          <label className="block text-xs font-semibold text-[#475569] mb-1.5">
            CPF <span className="font-normal opacity-75">(opcional)</span>
          </label>
          <div className="relative">
            <IdCard className="w-4 h-4 text-[#475569] absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              inputMode="numeric"
              value={formattedCpf}
              onChange={handleCpfChange}
              placeholder="000.000.000-00"
              className={`w-full h-11 pl-10 pr-3.5 rounded-xl border text-sm tabular-nums focus:outline-none ${
                cpfError ? 'border-[#DC2626]' : 'border-[#E2E8F0] focus:border-[#2563EB]'
              }`}
            />
          </div>
          {cpfError && (
            <p className="text-xs text-[#DC2626] mt-1">Informe um CPF válido com 11 dígitos.</p>
          )}
        </div>

        <button
          type="button"
          disabled={fullName.trim().length < 3 || cpfError}
          onClick={() => onUpdateProfile(fullName, cpfDigits)}
          className="w-full h-11 rounded-xl bg-[#2563EB] text-white font-bold text-sm hover:bg-blue-700 disabled:opacity-50 flex items-center justify-center gap-2"
        >
          <Check className="w-4 h-4" />
          Salvar dados do perfil
        </button>
      </div>

      {/* Rules & Holidays */}
      <div className="bg-white border border-[#E2E8F0] rounded-3xl p-6 shadow-xs space-y-3">
        <h3 className="text-base font-bold text-[#1E293B]">Jornada e regras</h3>
        <div className="space-y-2 text-xs">
          <div className="flex justify-between gap-2">
            <span className="text-[#475569]">Horário padrão</span>
            <span className="font-semibold text-[#1E293B] tabular-nums">
              {defaults.entrada}–{defaults.almocoInicio} / {defaults.almocoFim}–{defaults.saida}
            </span>
          </div>
          <div className="flex justify-between gap-2">
            <span className="text-[#475569]">Meta diária esperada</span>
            <span className="font-semibold text-[#1E293B] tabular-nums">
              {formatMinutesToHHmm(dailyTargetMin)}
            </span>
          </div>
          <div className="flex justify-between gap-2">
            <span className="text-[#475569]">Limite máximo diário</span>
            <span className="font-semibold text-[#1E293B]">10:00 (regra obrigatória)</span>
          </div>
          <div className="flex justify-between gap-2">
            <span className="text-[#475569]">Feriados ativos ({selectedYear})</span>
            <span className="font-semibold text-[#1E293B] tabular-nums">
              {activeHolidaysCount} datas (Brasil + SP)
            </span>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-2.5 pt-2">
          <button
            type="button"
            onClick={() => {
              setDefEntr(defaults.entrada)
              setDefAlmIni(defaults.almocoInicio)
              setDefAlmFim(defaults.almocoFim)
              setDefSaida(defaults.saida)
              setShowDefaultsModal(true)
            }}
            className="h-11 rounded-xl border border-[#E2E8F0] text-sm font-semibold text-[#1E293B] hover:bg-slate-50 flex items-center justify-center gap-2"
          >
            <Sliders className="w-4 h-4 text-[#2563EB]" />
            Horários
          </button>
          <button
            type="button"
            onClick={() => setShowHolidaysModal(true)}
            className="h-11 rounded-xl border border-[#E2E8F0] text-sm font-semibold text-[#1E293B] hover:bg-slate-50 flex items-center justify-center gap-2"
          >
            <Calendar className="w-4 h-4 text-[#2563EB]" />
            Ver feriados
          </button>
        </div>
      </div>

      {/* Account Actions */}
      <div className="bg-white border border-[#E2E8F0] rounded-3xl p-6 shadow-xs space-y-3">
        <h3 className="text-base font-bold text-[#1E293B]">Conta</h3>

        <button
          type="button"
          onClick={() => {
            setNewPass('')
            setConfirmPass('')
            setShowPasswordModal(true)
          }}
          className="w-full h-11 rounded-xl border border-[#E2E8F0] text-sm font-semibold text-[#1E293B] hover:bg-slate-50 flex items-center justify-center gap-2"
        >
          <Lock className="w-4 h-4 text-[#2563EB]" />
          Alterar senha
        </button>

        <button
          type="button"
          onClick={() => setShowSignOutConfirm(true)}
          className="w-full h-11 rounded-xl border border-red-200 text-sm font-semibold text-[#DC2626] hover:bg-red-50 flex items-center justify-center gap-2"
        >
          <LogOut className="w-4 h-4" />
          Sair da conta
        </button>
      </div>

      {/* Defaults Modal */}
      {showDefaultsModal && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-md w-full p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <h3 className="text-lg font-bold">Horários padrão</h3>
            <p className="text-xs text-[#475569]">
              Define sua jornada esperada por dia (máximo 10:00 diárias) e os horários do preenchimento rápido.
            </p>
            {defaultsInvalid && (
              <p className="text-xs text-[#DC2626] font-semibold">
                A jornada padrão precisa ser positiva e de no máximo 10:00.
              </p>
            )}
            <div className="grid grid-cols-2 gap-3">
              {[
                { label: 'Entrada', val: defEntr, set: setDefEntr },
                { label: 'Início Almoço', val: defAlmIni, set: setDefAlmIni },
                { label: 'Fim Almoço', val: defAlmFim, set: setDefAlmFim },
                { label: 'Saída', val: defSaida, set: setDefSaida }
              ].map((f) => (
                <div key={f.label}>
                  <label className="block text-xs font-semibold text-[#475569] mb-1">{f.label}</label>
                  <input
                    type="time"
                    value={f.val}
                    onChange={(e) => f.set(e.target.value)}
                    className="w-full h-10 px-2.5 rounded-xl border border-[#E2E8F0] text-sm font-bold tabular-nums"
                  />
                </div>
              ))}
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowDefaultsModal(false)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                disabled={defaultsInvalid}
                onClick={() => {
                  onSaveDefaults({
                    entrada: defEntr,
                    almocoInicio: defAlmIni,
                    almocoFim: defAlmFim,
                    saida: defSaida
                  })
                  setShowDefaultsModal(false)
                }}
                className="px-4 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold disabled:opacity-50"
              >
                Salvar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Holidays Manager Modal */}
      {showHolidaysModal && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-lg w-full max-h-[88vh] flex flex-col p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold">Feriados Brasil / SP ({selectedYear})</h3>
              <button
                type="button"
                onClick={() => setShowHolidaysModal(false)}
                className="w-9 h-9 rounded-lg flex items-center justify-center text-[#475569] hover:bg-slate-100"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="overflow-y-auto divide-y divide-[#E2E8F0] pr-1">
              {yearHolidays.map((h) => (
                <div key={`${h.date}_${h.isAutomatic}`} className="py-3 space-y-1">
                  <div className="flex items-center justify-between gap-2">
                    <span
                      className={`text-xs font-bold tabular-nums ${
                        h.isRemoved ? 'text-[#475569]' : 'text-[#2563EB]'
                      }`}
                    >
                      {fmtBrDate(h.date)}
                    </span>
                    <span
                      className={`text-[11px] font-semibold ${
                        h.isRemoved ? 'text-[#DC2626]' : 'text-[#475569]'
                      }`}
                    >
                      {h.isRemoved ? `${h.scopeLabel} · Removido` : h.scopeLabel}
                    </span>
                  </div>
                  <p className={`text-sm font-medium ${h.isRemoved ? 'text-slate-400 line-through' : 'text-[#1E293B]'}`}>
                    {h.name}
                  </p>
                  <div className="flex justify-end gap-2 pt-1">
                    {h.isRemoved ? (
                      <button
                        type="button"
                        onClick={() => onRestoreHoliday(h.date)}
                        className="px-2.5 py-1 rounded-lg text-xs font-semibold text-[#2563EB] hover:bg-blue-50"
                      >
                        Restaurar
                      </button>
                    ) : (
                      <>
                        <button
                          type="button"
                          onClick={() => {
                            setMovingHoliday(h)
                            setMoveTargetDate(h.date)
                          }}
                          className="px-2.5 py-1 rounded-lg text-xs font-semibold text-[#2563EB] hover:bg-blue-50"
                        >
                          Mudar data
                        </button>
                        <button
                          type="button"
                          onClick={() => onRemoveHoliday(h.date)}
                          className="px-2.5 py-1 rounded-lg text-xs font-semibold text-[#DC2626] hover:bg-red-50"
                        >
                          Remover
                        </button>
                      </>
                    )}
                  </div>
                </div>
              ))}
            </div>

            <div className="flex justify-end">
              <button
                type="button"
                onClick={() => setShowHolidaysModal(false)}
                className="px-5 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold"
              >
                Fechar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Move Holiday Date Modal */}
      {movingHoliday && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-sm w-full p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <h3 className="text-lg font-bold">Mudar data do feriado</h3>
            <p className="text-xs text-[#475569]">
              Escolha a nova data para <strong>{movingHoliday.name}</strong>:
            </p>
            <input
              type="date"
              value={moveTargetDate}
              onChange={(e) => setMoveTargetDate(e.target.value)}
              className="w-full h-11 px-3 rounded-xl border border-[#E2E8F0] text-sm tabular-nums"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setMovingHoliday(null)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                disabled={!moveTargetDate || moveTargetDate === movingHoliday.date}
                onClick={() => {
                  onMoveHoliday(movingHoliday.date, moveTargetDate, movingHoliday.name)
                  setMovingHoliday(null)
                }}
                className="px-4 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold disabled:opacity-50"
              >
                Mover
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Change Password Modal */}
      {showPasswordModal && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-sm w-full p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <h3 className="text-lg font-bold">Alterar senha</h3>
            <input
              type="password"
              value={newPass}
              onChange={(e) => setNewPass(e.target.value)}
              placeholder="Nova senha (mín. 6 caracteres)"
              className="w-full h-11 px-3.5 rounded-xl border border-[#E2E8F0] text-sm"
            />
            <input
              type="password"
              value={confirmPass}
              onChange={(e) => setConfirmPass(e.target.value)}
              placeholder="Confirmar nova senha"
              className="w-full h-11 px-3.5 rounded-xl border border-[#E2E8F0] text-sm"
            />
            {confirmPass && confirmPass !== newPass && (
              <p className="text-xs text-[#DC2626]">As senhas não coincidem.</p>
            )}
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowPasswordModal(false)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                disabled={newPass.length < 6 || newPass !== confirmPass}
                onClick={() => {
                  setShowPasswordModal(false)
                  onChangePassword(newPass, confirmPass)
                }}
                className="px-4 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold disabled:opacity-50"
              >
                Atualizar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Sign Out Confirm */}
      {showSignOutConfirm && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-sm w-full p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <h3 className="text-lg font-bold">Sair da conta</h3>
            <p className="text-sm text-[#475569]">
              Tem certeza de que deseja encerrar sua sessão no ControlePontoHC?
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowSignOutConfirm(false)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={() => {
                  setShowSignOutConfirm(false)
                  onSignOut()
                }}
                className="px-4 h-10 rounded-lg bg-[#DC2626] text-white text-sm font-semibold"
              >
                Sair
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
