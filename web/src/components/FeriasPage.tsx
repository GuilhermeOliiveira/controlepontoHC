import { useState } from 'react'
import { Calendar, Edit3, Plus, Sliders, Sun, Trash2, X } from 'lucide-react'
import {
  ALL_VACATION_STATUSES,
  VacationStatusLabels,
  vacationTotalCalendarDays,
  vacationTotalConsumedDays,
  type VacationConfig,
  type VacationPeriod,
  type VacationStatus
} from '../lib/models'

interface FeriasPageProps {
  vacations: VacationConfig
  onSavePeriod: (period: VacationPeriod) => void
  onDeletePeriod: (periodId: string) => void
  onUpdateAllowance: (days: number) => void
}

function fmtBrDate(iso: string): string {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso)) return iso
  const [y, m, d] = iso.split('-')
  return `${d}/${m}/${y}`
}

function addDaysIso(iso: string, delta: number): string {
  const [y, m, d] = iso.split('-').map(Number)
  const dt = new Date(Date.UTC(y, m - 1, d + delta))
  return `${dt.getUTCFullYear()}-${String(dt.getUTCMonth() + 1).padStart(2, '0')}-${String(dt.getUTCDate()).padStart(2, '0')}`
}

export function FeriasPage({
  vacations,
  onSavePeriod,
  onDeletePeriod,
  onUpdateAllowance
}: FeriasPageProps) {
  const [editingPeriod, setEditingPeriod] = useState<VacationPeriod | null>(null)
  const [creatingNew, setCreatingNew] = useState(false)
  const [deletingTarget, setDeletingTarget] = useState<VacationPeriod | null>(null)
  const [showAllowanceModal, setShowAllowanceModal] = useState(false)
  const [allowanceInput, setAllowanceInput] = useState(String(vacations.annualAllowanceDays))

  const todayIso = new Date().toISOString().slice(0, 10)
  const usedDays = vacations.periods.reduce((acc, p) => acc + vacationTotalConsumedDays(p), 0)
  const remainingDays = Math.max(0, vacations.annualAllowanceDays - usedDays)
  const progressPct =
    vacations.annualAllowanceDays > 0
      ? Math.min(100, Math.round((usedDays / vacations.annualAllowanceDays) * 100))
      : 0

  const nextPeriod = vacations.periods
    .filter((p) => p.endDate >= todayIso)
    .sort((a, b) => a.startDate.localeCompare(b.startDate))[0]

  return (
    <div className="space-y-5 pb-20 lg:pb-6">
      {/* Hero Card */}
      <div className="hero-gradient text-white rounded-3xl p-6 shadow-md border border-white/20 space-y-5">
        <div className="flex items-start justify-between gap-3">
          <div>
            <p className="text-xs text-blue-100 font-medium">Saldo disponível de férias</p>
            <p className="text-4xl font-extrabold tabular-nums mt-1">{remainingDays} dias</p>
          </div>
          <button
            type="button"
            onClick={() => {
              setAllowanceInput(String(vacations.annualAllowanceDays))
              setShowAllowanceModal(true)
            }}
            aria-label="Alterar saldo anual de férias"
            className="w-11 h-11 rounded-xl glass-panel flex items-center justify-center hover:bg-white/20"
          >
            <Sliders className="w-5 h-5" />
          </button>
        </div>

        <div className="space-y-1.5">
          <div className="flex items-center justify-between text-xs">
            <span className="text-blue-100">Utilizados / agendados: {usedDays} dias</span>
            <span className="font-bold tabular-nums">Direito: {vacations.annualAllowanceDays} dias</span>
          </div>
          <div className="w-full h-2.5 rounded-full bg-white/25 overflow-hidden">
            <div
              className="h-full rounded-full bg-white transition-all duration-300"
              style={{ width: `${progressPct}%` }}
            />
          </div>
        </div>

        {nextPeriod && (
          <div className="glass-panel rounded-2xl p-4 flex items-center justify-between gap-3">
            <div>
              <p className="text-xs text-blue-100">Próximas férias</p>
              <p className="text-sm font-bold tabular-nums">
                {fmtBrDate(nextPeriod.startDate)} · {vacationTotalCalendarDays(nextPeriod)} dias
              </p>
            </div>
            <span className="px-3 py-1 rounded-full bg-white/20 text-xs font-bold">
              {nextPeriod.startDate <= todayIso ? 'Em curso!' : 'Agendada'}
            </span>
          </div>
        )}
      </div>

      {/* Header + Add CTA */}
      <div className="flex items-center justify-between gap-3 flex-wrap">
        <div>
          <h3 className="text-base font-bold text-[#1E293B]">Períodos de férias</h3>
          <p className="text-xs text-[#475569]">
            Dias em férias são zerados na planilha exportada com observação &quot;Férias&quot;
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            setCreatingNew(true)
            setEditingPeriod({
              id: crypto.randomUUID(),
              startDate: todayIso,
              endDate: addDaysIso(todayIso, 14),
              sellDays: 0,
              status: 'PLANEJADA',
              notes: ''
            })
          }}
          className="h-11 px-4 rounded-xl bg-[#EA580C] text-black font-bold text-sm hover:opacity-90 flex items-center gap-2 shadow-xs"
        >
          <Plus className="w-4 h-4" />
          Agendar férias
        </button>
      </div>

      {/* Periods List */}
      {vacations.periods.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-3xl p-10 text-center space-y-2">
          <Sun className="w-10 h-10 text-[#2563EB]/60 mx-auto" />
          <p className="text-sm font-bold text-[#1E293B]">Nenhum período de férias cadastrado</p>
          <p className="text-xs text-[#475569]">
            Agende suas férias ou abonos para descontar automaticamente da meta mensal.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5">
          {vacations.periods.map((period) => {
            const daysCount = vacationTotalCalendarDays(period)
            return (
              <div
                key={period.id}
                className="bg-white border border-[#E2E8F0] rounded-2xl p-5 shadow-xs space-y-3"
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="space-y-1">
                    <span className="inline-block px-2.5 py-0.5 rounded-full bg-blue-50 text-[#2563EB] text-xs font-bold">
                      {VacationStatusLabels[period.status]}
                    </span>
                    <p className="text-sm font-bold text-[#1E293B] tabular-nums flex items-center gap-1.5">
                      <Calendar className="w-4 h-4 text-[#2563EB]" />
                      {fmtBrDate(period.startDate)} → {fmtBrDate(period.endDate)}
                    </p>
                  </div>
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      onClick={() => {
                        setCreatingNew(false)
                        setEditingPeriod(period)
                      }}
                      aria-label="Editar período"
                      className="w-9 h-9 rounded-lg flex items-center justify-center text-[#475569] hover:bg-slate-100"
                    >
                      <Edit3 className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setDeletingTarget(period)}
                      aria-label="Remover período"
                      className="w-9 h-9 rounded-lg flex items-center justify-center text-[#DC2626] hover:bg-red-50"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>

                <div className="flex flex-wrap gap-2 text-xs text-[#475569] tabular-nums">
                  <span className="px-2.5 py-1 rounded-full bg-[#E9EFF8] font-semibold">
                    {daysCount} dia(s) de descanso
                  </span>
                  {period.sellDays > 0 && (
                    <span className="px-2.5 py-1 rounded-full bg-amber-50 text-amber-800 font-semibold">
                      +{period.sellDays}d abono pecuniário
                    </span>
                  )}
                </div>

                {period.notes && (
                  <p className="text-xs text-[#475569] bg-[#F8FAFC] p-2.5 rounded-xl border border-[#E2E8F0]">
                    {period.notes}
                  </p>
                )}
              </div>
            )
          })}
        </div>
      )}

      {/* Vacation Editor Modal */}
      {editingPeriod && (
        <VacationPeriodModal
          initial={editingPeriod}
          isNew={creatingNew}
          onDismiss={() => setEditingPeriod(null)}
          onSave={(saved) => {
            onSavePeriod(saved)
            setEditingPeriod(null)
          }}
        />
      )}

      {/* Delete Confirm */}
      {deletingTarget && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-sm w-full p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <h3 className="text-lg font-bold">Remover férias</h3>
            <p className="text-sm text-[#475569]">
              Deseja remover este período de férias do seu controle?
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setDeletingTarget(null)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={() => {
                  onDeletePeriod(deletingTarget.id)
                  setDeletingTarget(null)
                }}
                className="px-4 h-10 rounded-lg bg-[#DC2626] text-white text-sm font-semibold hover:bg-red-700"
              >
                Remover
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Annual Allowance Modal */}
      {showAllowanceModal && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-sm w-full p-6 border border-[#E2E8F0] shadow-xl space-y-4">
            <h3 className="text-lg font-bold">Direito anual de férias</h3>
            <input
              type="number"
              min={1}
              max={60}
              value={allowanceInput}
              onChange={(e) => setAllowanceInput(e.target.value)}
              className="w-full h-11 px-3.5 rounded-xl border border-[#E2E8F0] text-sm tabular-nums"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowAllowanceModal(false)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={() => {
                  const parsed = Math.min(60, Math.max(1, Number(allowanceInput) || 30))
                  onUpdateAllowance(parsed)
                  setShowAllowanceModal(false)
                }}
                className="px-4 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold"
              >
                Salvar
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function VacationPeriodModal({
  initial,
  isNew,
  onDismiss,
  onSave
}: {
  initial: VacationPeriod
  isNew: boolean
  onDismiss: () => void
  onSave: (period: VacationPeriod) => void
}) {
  const [startDate, setStartDate] = useState(initial.startDate)
  const [endDate, setEndDate] = useState(initial.endDate)
  const [sellDays, setSellDays] = useState(initial.sellDays)
  const [status, setStatus] = useState<VacationStatus>(initial.status)
  const [notes, setNotes] = useState(initial.notes)

  const daysCount = vacationTotalCalendarDays({ startDate, endDate })
  const validRange = startDate.length === 10 && endDate.length === 10 && endDate >= startDate

  return (
    <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
      <div className="bg-white rounded-2xl max-w-md w-full p-6 border border-[#E2E8F0] shadow-xl space-y-4">
        <div className="flex items-center justify-between">
          <h3 className="text-lg font-bold">{isNew ? 'Agendar férias' : 'Editar férias'}</h3>
          <button
            type="button"
            onClick={onDismiss}
            className="w-9 h-9 rounded-lg flex items-center justify-center text-[#475569] hover:bg-slate-100"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#475569] mb-1">Início</label>
            <input
              type="date"
              value={startDate}
              onChange={(e) => {
                const v = e.target.value
                setStartDate(v)
                if (v && endDate < v) setEndDate(addDaysIso(v, 14))
              }}
              className="w-full h-10 px-2.5 rounded-xl border border-[#E2E8F0] text-sm tabular-nums"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#475569] mb-1">Fim</label>
            <input
              type="date"
              value={endDate}
              onChange={(e) => setEndDate(e.target.value)}
              className="w-full h-10 px-2.5 rounded-xl border border-[#E2E8F0] text-sm tabular-nums"
            />
          </div>
        </div>

        <div className="flex flex-wrap gap-1.5">
          {[10, 15, 20, 30].map((d) => (
            <button
              key={d}
              type="button"
              onClick={() => setEndDate(addDaysIso(startDate, d - 1))}
              className="px-3 py-1 rounded-full border border-[#E2E8F0] text-xs font-semibold text-[#475569] hover:bg-slate-100"
            >
              {d} dias
            </button>
          ))}
        </div>

        <p className={`text-xs font-semibold ${validRange ? 'text-[#2563EB]' : 'text-[#DC2626]'}`}>
          {validRange
            ? `Duração selecionada: ${daysCount} dia(s)`
            : 'A data final deve ser igual ou posterior à inicial.'}
        </p>

        <div className="flex items-center justify-between">
          <span className="text-sm font-medium text-[#1E293B]">Abono (vender dias)</span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={sellDays <= 0}
              onClick={() => setSellDays((v) => Math.max(0, v - 1))}
              className="w-8 h-8 rounded-lg border border-[#E2E8F0] font-bold disabled:opacity-40"
            >
              −
            </button>
            <span className="text-sm font-bold tabular-nums w-8 text-center">{sellDays}d</span>
            <button
              type="button"
              disabled={sellDays >= 10}
              onClick={() => setSellDays((v) => Math.min(10, v + 1))}
              className="w-8 h-8 rounded-lg border border-[#E2E8F0] font-bold disabled:opacity-40"
            >
              +
            </button>
          </div>
        </div>

        <div className="flex flex-wrap gap-1.5">
          {ALL_VACATION_STATUSES.map((st) => (
            <button
              key={st}
              type="button"
              onClick={() => setStatus(st)}
              className={`px-3 py-1 rounded-full text-xs font-semibold border ${
                status === st
                  ? 'bg-[#2563EB] text-white border-[#2563EB]'
                  : 'bg-white text-[#475569] border-[#E2E8F0]'
              }`}
            >
              {VacationStatusLabels[st]}
            </button>
          ))}
        </div>

        <input
          type="text"
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          placeholder="Observação (opcional)"
          className="w-full h-11 px-3.5 rounded-xl border border-[#E2E8F0] text-sm"
        />

        <div className="flex justify-end gap-2 pt-2">
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] hover:bg-slate-100"
          >
            Cancelar
          </button>
          <button
            type="button"
            disabled={!validRange}
            onClick={() =>
              onSave({
                id: initial.id,
                startDate,
                endDate,
                sellDays,
                status,
                notes: notes.trim()
              })
            }
            className="px-5 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold disabled:opacity-50"
          >
            Salvar
          </button>
        </div>
      </div>
    </div>
  )
}
