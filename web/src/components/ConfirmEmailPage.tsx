import { useState, type FormEvent } from 'react'
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Mail,
  Moon,
  RefreshCw,
  Sun
} from 'lucide-react'
import { supabase } from '../lib/supabase'
import type { ThemeMode } from '../lib/theme'

export type ConfirmEmailStatus = 'verifying' | 'pending' | 'success' | 'error'

interface ConfirmEmailPageProps {
  status: ConfirmEmailStatus
  email?: string | null
  errorMessage?: string | null
  hasActiveSession: boolean
  theme: ThemeMode
  onToggleTheme: () => void
  onContinueToApp: () => void
  onBackToLogin: () => void
}

function friendlyConfirmError(err: unknown): string {
  const raw = err instanceof Error ? err.message : String(err ?? '')
  const lower = raw.toLowerCase()
  if (lower.includes('expired') || lower.includes('invalid')) {
    return 'Link inválido ou expirado. Solicite um novo e-mail de confirmação.'
  }
  if (lower.includes('rate limit') || raw.includes('429')) {
    return 'Muitas solicitações em sequência. Aguarde alguns minutos e tente novamente.'
  }
  if (lower.includes('failed to fetch') || lower.includes('network')) {
    return 'Sem conexão com a internet. Verifique sua rede.'
  }
  return raw ? raw.slice(0, 200) : 'Não foi possível confirmar seu e-mail.'
}

export function ConfirmEmailPage({
  status,
  email,
  errorMessage,
  hasActiveSession,
  theme,
  onToggleTheme,
  onContinueToApp,
  onBackToLogin
}: ConfirmEmailPageProps) {
  const [targetEmail, setTargetEmail] = useState(email ?? '')
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [localError, setLocalError] = useState<string | null>(null)
  const [localInfo, setLocalInfo] = useState<string | null>(null)

  async function handleResend(e: FormEvent) {
    e.preventDefault()
    const clean = targetEmail.trim()
    if (!clean.includes('@')) {
      setLocalError('Informe um e-mail válido para reenviar a confirmação.')
      return
    }
    setIsSubmitting(true)
    setLocalError(null)
    setLocalInfo(null)
    try {
      const { error } = await supabase.auth.resend({
        type: 'signup',
        email: clean,
        options: { emailRedirectTo: window.location.origin }
      })
      if (error) throw error
      setLocalInfo(
        `Novo link de confirmação enviado para ${clean}. Verifique sua caixa de entrada e spam.`
      )
    } catch (err) {
      setLocalError(friendlyConfirmError(err))
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <div className="min-h-screen bg-[#F8FAFC] dark:bg-[#0B1120] text-[#1E293B] dark:text-[#F1F5F9] flex flex-col">
      <header className="max-w-4xl w-full mx-auto px-6 pt-6 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-[#2563EB] text-white flex items-center justify-center shadow-sm">
            <Clock className="w-5 h-5" />
          </div>
          <div>
            <span className="text-base font-extrabold tracking-tight block leading-none">
              ControlePontoHC
            </span>
            <span className="text-xs text-[#64748B] dark:text-[#94A3B8]">
              Confirmação de e-mail
            </span>
          </div>
        </div>
        <button
          type="button"
          onClick={onToggleTheme}
          title={theme === 'dark' ? 'Mudar para tema claro' : 'Mudar para tema escuro'}
          className="h-9 px-3 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#111827] text-[#475569] dark:text-[#CBD5E1] text-xs font-semibold flex items-center gap-1.5 hover:bg-slate-50 dark:hover:bg-[#1E293B] transition-colors"
        >
          {theme === 'dark' ? (
            <Sun className="w-4 h-4 text-amber-400" />
          ) : (
            <Moon className="w-4 h-4" />
          )}
          <span>{theme === 'dark' ? 'Claro' : 'Escuro'}</span>
        </button>
      </header>

      <main className="flex-1 flex items-center justify-center p-6">
        <div className="w-full max-w-md bg-white dark:bg-[#111827] rounded-3xl border border-[#E2E8F0] dark:border-[#1E293B] shadow-xl p-6 sm:p-8 space-y-6">
          {status === 'verifying' && (
            <div className="text-center space-y-4 py-4">
              <div className="w-16 h-16 mx-auto rounded-2xl bg-blue-50 dark:bg-blue-950/60 text-[#2563EB] dark:text-blue-400 flex items-center justify-center">
                <RefreshCw className="w-8 h-8 animate-spin" />
              </div>
              <div className="space-y-1.5">
                <h1 className="text-xl font-bold">Confirmando seu e-mail…</h1>
                <p className="text-sm text-[#475569] dark:text-[#94A3B8]">
                  Aguarde um instante enquanto validamos o link de confirmação.
                </p>
              </div>
            </div>
          )}

          {status === 'success' && (
            <div className="space-y-6">
              <div className="text-center space-y-3">
                <div className="w-16 h-16 mx-auto rounded-2xl bg-emerald-50 dark:bg-emerald-950/50 text-emerald-600 dark:text-emerald-400 flex items-center justify-center border border-emerald-200 dark:border-emerald-800/60">
                  <CheckCircle2 className="w-8 h-8" />
                </div>
                <h1 className="text-2xl font-extrabold tracking-tight">E-mail confirmado!</h1>
                <p className="text-sm text-[#475569] dark:text-[#94A3B8] leading-relaxed">
                  {email ? (
                    <>
                      O endereço{' '}
                      <strong className="text-[#1E293B] dark:text-white">{email}</strong> foi
                      verificado com sucesso. Sua conta já está ativa.
                    </>
                  ) : (
                    'Seu endereço de e-mail foi verificado com sucesso. Sua conta já está ativa.'
                  )}
                </p>
              </div>

              <div className="rounded-2xl bg-emerald-50/70 dark:bg-emerald-950/30 border border-emerald-200 dark:border-emerald-900/60 p-4 text-xs text-emerald-800 dark:text-emerald-300 leading-relaxed">
                Agora você pode registrar suas batidas, importar a planilha da catraca e sincronizar
                seus dados entre o celular e o computador.
              </div>

              <button
                type="button"
                onClick={hasActiveSession ? onContinueToApp : onBackToLogin}
                className="w-full h-12 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white font-bold text-sm shadow-sm transition-colors"
              >
                {hasActiveSession ? 'Acessar o sistema' : 'Ir para o login'}
              </button>
            </div>
          )}

          {(status === 'pending' || status === 'error') && (
            <div className="space-y-5">
              <div className="text-center space-y-2.5">
                <div
                  className={`w-16 h-16 mx-auto rounded-2xl flex items-center justify-center border ${
                    status === 'error'
                      ? 'bg-red-50 dark:bg-red-950/50 text-red-600 dark:text-red-400 border-red-200 dark:border-red-900/60'
                      : 'bg-blue-50 dark:bg-blue-950/50 text-[#2563EB] dark:text-blue-400 border-blue-200 dark:border-blue-900/60'
                  }`}
                >
                  {status === 'error' ? (
                    <AlertTriangle className="w-8 h-8" />
                  ) : (
                    <Mail className="w-8 h-8" />
                  )}
                </div>
                <h1 className="text-xl font-extrabold tracking-tight">
                  {status === 'error' ? 'Link inválido ou expirado' : 'Confirme seu e-mail'}
                </h1>
                <p className="text-sm text-[#475569] dark:text-[#94A3B8] leading-relaxed">
                  {status === 'error'
                    ? errorMessage ||
                      'Não foi possível validar o link de confirmação. Solicite um novo link abaixo.'
                    : email
                      ? (
                          <>
                            Enviamos um link de confirmação para{' '}
                            <strong className="text-[#1E293B] dark:text-white">{email}</strong>.
                            Abra sua caixa de entrada (ou spam) e clique no link para ativar sua conta.
                          </>
                        )
                      : 'Enviamos um link de confirmação para o seu e-mail. Abra sua caixa de entrada (ou spam) e clique no link para ativar sua conta.'}
                </p>
              </div>

              {localError && (
                <div className="rounded-xl border border-red-200 dark:border-red-900/70 bg-red-50 dark:bg-red-950/40 px-3.5 py-2.5 text-xs font-medium text-red-700 dark:text-red-300 flex items-start gap-2">
                  <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{localError}</span>
                </div>
              )}

              {localInfo && (
                <div className="rounded-xl border border-emerald-200 dark:border-emerald-900/70 bg-emerald-50 dark:bg-emerald-950/40 px-3.5 py-2.5 text-xs font-medium text-emerald-800 dark:text-emerald-300 flex items-start gap-2">
                  <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{localInfo}</span>
                </div>
              )}

              <form onSubmit={handleResend} className="space-y-3">
                <div className="space-y-1.5">
                  <label className="text-xs font-semibold text-[#475569] dark:text-[#94A3B8] block">
                    E-mail da conta
                  </label>
                  <div className="relative">
                    <Mail className="w-4 h-4 text-[#64748B] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="email"
                      value={targetEmail}
                      onChange={(e) => {
                        setTargetEmail(e.target.value)
                        setLocalError(null)
                      }}
                      placeholder="seu@email.com"
                      className="w-full h-11 pl-10 pr-3.5 rounded-xl border border-[#CBD5E1] dark:border-[#334155] bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
                    />
                  </div>
                </div>

                <button
                  type="submit"
                  disabled={isSubmitting || !targetEmail.includes('@')}
                  className="w-full h-11 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-bold disabled:opacity-50 transition-colors"
                >
                  {isSubmitting ? 'Reenviando…' : 'Reenviar link de confirmação'}
                </button>
              </form>

              <button
                type="button"
                onClick={onBackToLogin}
                className="w-full h-10 rounded-xl text-xs font-semibold text-[#475569] dark:text-[#94A3B8] hover:bg-slate-100 dark:hover:bg-[#1E293B] flex items-center justify-center gap-1.5 transition-colors"
              >
                <ArrowLeft className="w-4 h-4" />
                Voltar para o login
              </button>
            </div>
          )}
        </div>
      </main>
    </div>
  )
}
