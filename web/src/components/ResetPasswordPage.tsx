import { useState, type FormEvent } from 'react'
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Eye,
  EyeOff,
  Lock,
  Mail,
  Moon,
  RefreshCw,
  Sun
} from 'lucide-react'
import { supabase } from '../lib/supabase'
import type { ThemeMode } from '../lib/theme'

export type ResetPasswordStatus = 'verifying' | 'ready' | 'success' | 'error'

interface ResetPasswordPageProps {
  status: ResetPasswordStatus
  email?: string | null
  errorMessage?: string | null
  hasActiveSession: boolean
  theme: ThemeMode
  onToggleTheme: () => void
  onCompleted: () => void
  onContinueToApp: () => void
  onBackToLogin: () => void
  onBeforeRequestNewLink?: () => void
}

function friendlyResetError(err: unknown): string {
  const raw = err instanceof Error ? err.message : String(err ?? '')
  const lower = raw.toLowerCase()
  if (lower.includes('different from the old password')) {
    return 'A nova senha precisa ser diferente da senha atual.'
  }
  if (lower.includes('expired') || lower.includes('invalid')) {
    return 'Este link de recuperação expirou ou já foi utilizado. Solicite um novo link.'
  }
  if (lower.includes('rate limit') || raw.includes('429')) {
    return 'Muitas tentativas em sequência. Aguarde alguns minutos e tente novamente.'
  }
  if (lower.includes('failed to fetch') || lower.includes('network')) {
    return 'Sem conexão com a internet. Verifique sua rede.'
  }
  return raw ? raw.slice(0, 200) : 'Não foi possível redefinir a senha.'
}

export function ResetPasswordPage({
  status,
  email,
  errorMessage,
  hasActiveSession,
  theme,
  onToggleTheme,
  onCompleted,
  onContinueToApp,
  onBackToLogin,
  onBeforeRequestNewLink
}: ResetPasswordPageProps) {
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [showNew, setShowNew] = useState(false)
  const [showConfirm, setShowConfirm] = useState(false)
  const [requestEmail, setRequestEmail] = useState(email ?? '')
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [localError, setLocalError] = useState<string | null>(null)
  const [localInfo, setLocalInfo] = useState<string | null>(null)

  const passwordsMismatch = confirmPassword.length > 0 && confirmPassword !== newPassword
  const canSave = newPassword.length >= 6 && newPassword === confirmPassword && !isSubmitting

  async function handleSavePassword(e: FormEvent) {
    e.preventDefault()
    if (newPassword.length < 6) {
      setLocalError('A nova senha deve ter pelo menos 6 caracteres.')
      return
    }
    if (newPassword !== confirmPassword) {
      setLocalError('As senhas não coincidem.')
      return
    }
    setIsSubmitting(true)
    setLocalError(null)
    try {
      const { error } = await supabase.auth.updateUser({ password: newPassword })
      if (error) throw error
      onCompleted()
    } catch (err) {
      setLocalError(friendlyResetError(err))
    } finally {
      setIsSubmitting(false)
    }
  }

  async function handleRequestNewLink(e: FormEvent) {
    e.preventDefault()
    const clean = requestEmail.trim()
    if (!clean.includes('@')) {
      setLocalError('Informe um e-mail válido.')
      return
    }
    setIsSubmitting(true)
    setLocalError(null)
    setLocalInfo(null)
    try {
      onBeforeRequestNewLink?.()
      const { error } = await supabase.auth.resetPasswordForEmail(clean, {
        redirectTo: window.location.origin
      })
      if (error) throw error
      setLocalInfo(`Novo link de recuperação enviado para ${clean}. Confira sua caixa de entrada e spam.`)
    } catch (err) {
      setLocalError(friendlyResetError(err))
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
              Redefinição de senha
            </span>
          </div>
        </div>
        <button
          type="button"
          onClick={onToggleTheme}
          title={theme === 'dark' ? 'Mudar para tema claro' : 'Mudar para tema escuro'}
          className="h-9 px-3 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#111827] text-[#475569] dark:text-[#CBD5E1] text-xs font-semibold flex items-center gap-1.5 hover:bg-slate-50 dark:hover:bg-[#1E293B] transition-colors"
        >
          {theme === 'dark' ? <Sun className="w-4 h-4 text-amber-400" /> : <Moon className="w-4 h-4" />}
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
                <h1 className="text-xl font-bold">Validando link de recuperação…</h1>
                <p className="text-sm text-[#475569] dark:text-[#94A3B8]">
                  Aguarde um instante enquanto preparamos a troca de senha.
                </p>
              </div>
            </div>
          )}

          {status === 'ready' && (
            <form onSubmit={handleSavePassword} className="space-y-5">
              <div className="text-center space-y-2.5">
                <div className="w-16 h-16 mx-auto rounded-2xl bg-blue-50 dark:bg-blue-950/50 text-[#2563EB] dark:text-blue-400 border border-blue-200 dark:border-blue-900/60 flex items-center justify-center">
                  <Lock className="w-8 h-8" />
                </div>
                <h1 className="text-2xl font-extrabold tracking-tight">Criar nova senha</h1>
                <p className="text-sm text-[#475569] dark:text-[#94A3B8] leading-relaxed">
                  {email ? (
                    <>
                      Defina uma nova senha para a conta{' '}
                      <strong className="text-[#1E293B] dark:text-white">{email}</strong>.
                    </>
                  ) : (
                    'Link de recuperação validado. Escolha uma nova senha para sua conta.'
                  )}
                </p>
              </div>

              {localError && (
                <div className="rounded-xl border border-red-200 dark:border-red-900/70 bg-red-50 dark:bg-red-950/40 px-3.5 py-2.5 text-xs font-medium text-red-700 dark:text-red-300 flex items-start gap-2">
                  <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{localError}</span>
                </div>
              )}

              <div className="space-y-1.5">
                <label className="text-xs font-semibold text-[#475569] dark:text-[#94A3B8] block">
                  Nova senha
                </label>
                <div className="relative">
                  <Lock className="w-4 h-4 text-[#64748B] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type={showNew ? 'text' : 'password'}
                    value={newPassword}
                    onChange={(e) => {
                      setNewPassword(e.target.value)
                      setLocalError(null)
                    }}
                    placeholder="Mínimo 6 caracteres"
                    autoComplete="new-password"
                    className="w-full h-11 pl-10 pr-11 rounded-xl border border-[#CBD5E1] dark:border-[#334155] bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
                  />
                  <button
                    type="button"
                    onClick={() => setShowNew((v) => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-[#64748B] dark:text-[#94A3B8] hover:text-[#1E293B] dark:hover:text-white"
                  >
                    {showNew ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-semibold text-[#475569] dark:text-[#94A3B8] block">
                  Confirmar nova senha
                </label>
                <div className="relative">
                  <Lock className="w-4 h-4 text-[#64748B] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type={showConfirm ? 'text' : 'password'}
                    value={confirmPassword}
                    onChange={(e) => {
                      setConfirmPassword(e.target.value)
                      setLocalError(null)
                    }}
                    placeholder="Repita a nova senha"
                    autoComplete="new-password"
                    className={`w-full h-11 pl-10 pr-11 rounded-xl border bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] focus:outline-none focus:ring-2 focus:ring-[#2563EB] ${
                      passwordsMismatch
                        ? 'border-red-500'
                        : 'border-[#CBD5E1] dark:border-[#334155]'
                    }`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirm((v) => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-[#64748B] dark:text-[#94A3B8] hover:text-[#1E293B] dark:hover:text-white"
                  >
                    {showConfirm ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
                {passwordsMismatch && (
                  <p className="text-xs text-red-600 dark:text-red-400 font-medium">
                    As senhas não coincidem.
                  </p>
                )}
              </div>

              <button
                type="submit"
                disabled={!canSave}
                className="w-full h-12 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white font-bold text-sm shadow-sm disabled:opacity-50 transition-colors"
              >
                {isSubmitting ? 'Salvando senha…' : 'Salvar nova senha'}
              </button>

              <button
                type="button"
                onClick={hasActiveSession ? onContinueToApp : onBackToLogin}
                className="w-full h-10 rounded-xl text-xs font-semibold text-[#475569] dark:text-[#94A3B8] hover:bg-slate-100 dark:hover:bg-[#1E293B] transition-colors"
              >
                {hasActiveSession ? 'Agora não, ir para o sistema' : 'Voltar para o login'}
              </button>
            </form>
          )}

          {status === 'success' && (
            <div className="space-y-6">
              <div className="text-center space-y-3">
                <div className="w-16 h-16 mx-auto rounded-2xl bg-emerald-50 dark:bg-emerald-950/50 text-emerald-600 dark:text-emerald-400 border border-emerald-200 dark:border-emerald-800/60 flex items-center justify-center">
                  <CheckCircle2 className="w-8 h-8" />
                </div>
                <h1 className="text-2xl font-extrabold tracking-tight">Senha alterada!</h1>
                <p className="text-sm text-[#475569] dark:text-[#94A3B8] leading-relaxed">
                  Sua nova senha foi salva com sucesso. Você já pode usar o sistema normalmente.
                </p>
              </div>

              <button
                type="button"
                onClick={hasActiveSession ? onContinueToApp : onBackToLogin}
                className="w-full h-12 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white font-bold text-sm shadow-sm transition-colors"
              >
                {hasActiveSession ? 'Continuar para o sistema' : 'Ir para o login'}
              </button>
            </div>
          )}

          {status === 'error' && (
            <div className="space-y-5">
              <div className="text-center space-y-2.5">
                <div className="w-16 h-16 mx-auto rounded-2xl bg-red-50 dark:bg-red-950/50 text-red-600 dark:text-red-400 border border-red-200 dark:border-red-900/60 flex items-center justify-center">
                  <AlertTriangle className="w-8 h-8" />
                </div>
                <h1 className="text-xl font-extrabold tracking-tight">Link expirado ou inválido</h1>
                <p className="text-sm text-[#475569] dark:text-[#94A3B8] leading-relaxed">
                  {errorMessage ||
                    'Este link de redefinição de senha expirou ou já foi utilizado. Solicite um novo link abaixo.'}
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

              <form onSubmit={handleRequestNewLink} className="space-y-3">
                <div className="relative">
                  <Mail className="w-4 h-4 text-[#64748B] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="email"
                    value={requestEmail}
                    onChange={(e) => {
                      setRequestEmail(e.target.value)
                      setLocalError(null)
                    }}
                    placeholder="seu@email.com"
                    className="w-full h-11 pl-10 pr-3.5 rounded-xl border border-[#CBD5E1] dark:border-[#334155] bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
                  />
                </div>
                <button
                  type="submit"
                  disabled={isSubmitting || !requestEmail.includes('@')}
                  className="w-full h-11 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white font-bold text-xs disabled:opacity-50 transition-colors"
                >
                  {isSubmitting ? 'Enviando…' : 'Enviar novo link de recuperação'}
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
