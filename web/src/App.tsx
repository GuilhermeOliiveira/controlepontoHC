import { useEffect, useState } from 'react'
import { Clock } from 'lucide-react'
import { AuthPage } from './components/AuthPage'
import { AppShell } from './components/AppShell'
import { ConfirmEmailPage, type ConfirmEmailStatus } from './components/ConfirmEmailPage'
import { ResetPasswordPage, type ResetPasswordStatus } from './components/ResetPasswordPage'
import {
  clearAuthUrlParams,
  friendlyEmailLinkError,
  parseAuthEmailLink
} from './lib/authLink'
import './lib/firebase'
import type { UserProfile } from './lib/models'
import { pontoRepo } from './lib/pontoRepository'
import { supabase } from './lib/supabase'
import { applyTheme, getInitialTheme, toggleThemeMode, type ThemeMode } from './lib/theme'

const PENDING_RECOVERY_KEY = 'cp_hc_pending_recovery_at'

type EmailOverlayScreen =
  | { kind: 'NONE' }
  | {
      kind: 'CONFIRM_EMAIL'
      status: ConfirmEmailStatus
      email?: string | null
      errorMessage?: string | null
    }
  | {
      kind: 'RESET_PASSWORD'
      status: ResetPasswordStatus
      email?: string | null
      errorMessage?: string | null
    }

function markPendingRecovery(): void {
  try {
    window.localStorage.setItem(PENDING_RECOVERY_KEY, String(Date.now()))
  } catch {
    // ignore
  }
}

function hasRecentPendingRecovery(): boolean {
  try {
    const raw = window.localStorage.getItem(PENDING_RECOVERY_KEY)
    if (!raw) return false
    const ts = Number(raw)
    return Number.isFinite(ts) && Date.now() - ts <= 7_200_000
  } catch {
    return false
  }
}

function consumePendingRecovery(): boolean {
  const valid = hasRecentPendingRecovery()
  try {
    window.localStorage.removeItem(PENDING_RECOVERY_KEY)
  } catch {
    // ignore
  }
  return valid
}

export function App() {
  const [theme, setTheme] = useState<ThemeMode>(() => getInitialTheme())
  const [loading, setLoading] = useState(true)
  const [profile, setProfile] = useState<UserProfile | null>(null)
  const [emailScreen, setEmailScreen] = useState<EmailOverlayScreen>({ kind: 'NONE' })

  useEffect(() => {
    applyTheme(theme)
  }, [theme])

  function handleToggleTheme() {
    setTheme((prev) => toggleThemeMode(prev))
  }

  useEffect(() => {
    let mounted = true
    const parsed = parseAuthEmailLink(
      window.location.search,
      window.location.hash,
      hasRecentPendingRecovery()
    )

    async function processInitialAuth() {
      if (parsed.actionKind === 'CONFIRM_EMAIL') {
        if (parsed.error || parsed.errorCode) {
          clearAuthUrlParams()
          if (mounted) {
            setEmailScreen({
              kind: 'CONFIRM_EMAIL',
              status: 'error',
              errorMessage: friendlyEmailLinkError(parsed.errorCode, parsed.errorDescription)
            })
            setLoading(false)
          }
          return
        }

        if (parsed.tokenHash && (parsed.type === 'signup' || parsed.type === 'email' || parsed.type === 'email_change')) {
          if (mounted) setEmailScreen({ kind: 'CONFIRM_EMAIL', status: 'verifying' })
          const { data, error } = await supabase.auth.verifyOtp({
            token_hash: parsed.tokenHash,
            type: parsed.type
          })
          clearAuthUrlParams()
          if (!mounted) return
          if (error) {
            setEmailScreen({
              kind: 'CONFIRM_EMAIL',
              status: 'error',
              errorMessage: friendlyEmailLinkError(null, error.message)
            })
            setLoading(false)
            return
          }
          if (data.session) {
            const prof = await pontoRepo.loadCurrentProfile()
            if (mounted) setProfile(prof)
          }
          if (mounted) {
            setEmailScreen({
              kind: 'CONFIRM_EMAIL',
              status: 'success',
              email: data.user?.email ?? data.session?.user?.email ?? null
            })
            setLoading(false)
          }
          return
        }

        if (parsed.code) {
          if (mounted) setEmailScreen({ kind: 'CONFIRM_EMAIL', status: 'verifying' })
          const { data: sessionBefore } = await supabase.auth.getSession()
          let activeSession = sessionBefore.session
          if (!activeSession) {
            const { data: exchanged, error } = await supabase.auth.exchangeCodeForSession(parsed.code)
            clearAuthUrlParams()
            if (!mounted) return
            if (error) {
              setEmailScreen({
                kind: 'CONFIRM_EMAIL',
                status: 'error',
                errorMessage: friendlyEmailLinkError(null, error.message)
              })
              setLoading(false)
              return
            }
            activeSession = exchanged.session
          } else {
            clearAuthUrlParams()
          }

          if (activeSession) {
            const prof = await pontoRepo.loadCurrentProfile()
            if (mounted) setProfile(prof)
          }
          if (mounted) {
            setEmailScreen({
              kind: 'CONFIRM_EMAIL',
              status: 'success',
              email: activeSession?.user?.email ?? null
            })
            setLoading(false)
          }
          return
        }

        if (parsed.accessToken || parsed.type) {
          if (mounted) setEmailScreen({ kind: 'CONFIRM_EMAIL', status: 'verifying' })
          const { data } = await supabase.auth.getSession()
          clearAuthUrlParams()
          if (!mounted) return
          if (data.session) {
            const prof = await pontoRepo.loadCurrentProfile()
            if (mounted) {
              setProfile(prof)
              setEmailScreen({
                kind: 'CONFIRM_EMAIL',
                status: 'success',
                email: data.session.user?.email ?? null
              })
            }
          } else {
            setEmailScreen({
              kind: 'CONFIRM_EMAIL',
              status: 'success',
              email: null
            })
          }
          if (mounted) setLoading(false)
          return
        }
      }

      if (parsed.actionKind === 'RESET_PASSWORD') {
        consumePendingRecovery()
        if (parsed.error || parsed.errorCode) {
          clearAuthUrlParams()
          if (mounted) {
            setEmailScreen({
              kind: 'RESET_PASSWORD',
              status: 'error',
              errorMessage: friendlyEmailLinkError(
                parsed.errorCode,
                parsed.errorDescription,
                'Este link de redefinição de senha expirou ou é inválido.'
              )
            })
            setLoading(false)
          }
          return
        }

        if (parsed.tokenHash) {
          if (mounted) setEmailScreen({ kind: 'RESET_PASSWORD', status: 'verifying' })
          const { data, error } = await supabase.auth.verifyOtp({
            token_hash: parsed.tokenHash,
            type: 'recovery'
          })
          clearAuthUrlParams()
          if (!mounted) return
          if (error) {
            setEmailScreen({
              kind: 'RESET_PASSWORD',
              status: 'error',
              errorMessage: friendlyEmailLinkError(null, error.message)
            })
            setLoading(false)
            return
          }
          if (data.session) {
            const prof = await pontoRepo.loadCurrentProfile()
            if (mounted) setProfile(prof)
          }
          if (mounted) {
            setEmailScreen({
              kind: 'RESET_PASSWORD',
              status: 'ready',
              email: data.user?.email ?? data.session?.user?.email ?? null
            })
            setLoading(false)
          }
          return
        }

        if (parsed.code) {
          if (mounted) setEmailScreen({ kind: 'RESET_PASSWORD', status: 'verifying' })
          const { data: sessionBefore } = await supabase.auth.getSession()
          let activeSession = sessionBefore.session
          if (!activeSession) {
            const { data: exchanged, error } = await supabase.auth.exchangeCodeForSession(parsed.code)
            clearAuthUrlParams()
            if (!mounted) return
            if (error) {
              setEmailScreen({
                kind: 'RESET_PASSWORD',
                status: 'error',
                errorMessage: friendlyEmailLinkError(null, error.message)
              })
              setLoading(false)
              return
            }
            activeSession = exchanged.session
          } else {
            clearAuthUrlParams()
          }
          if (activeSession) {
            const prof = await pontoRepo.loadCurrentProfile()
            if (mounted) setProfile(prof)
          }
          if (mounted) {
            setEmailScreen({
              kind: 'RESET_PASSWORD',
              status: activeSession ? 'ready' : 'error',
              email: activeSession?.user?.email ?? null,
              errorMessage: activeSession
                ? null
                : 'Não foi possível validar o link de recuperação. Solicite um novo link.'
            })
            setLoading(false)
          }
          return
        }

        if (parsed.accessToken || parsed.type === 'recovery') {
          const { data } = await supabase.auth.getSession()
          clearAuthUrlParams()
          if (!mounted) return
          if (data.session) {
            const prof = await pontoRepo.loadCurrentProfile()
            if (mounted) {
              setProfile(prof)
              setEmailScreen({
                kind: 'RESET_PASSWORD',
                status: 'ready',
                email: data.session.user?.email ?? null
              })
            }
          } else {
            setEmailScreen({
              kind: 'RESET_PASSWORD',
              status: 'ready',
              email: null
            })
          }
          if (mounted) setLoading(false)
          return
        }
      }

      // Default session hydration
      const { data } = await supabase.auth.getSession()
      if (data.session && mounted) {
        const prof = await pontoRepo.loadCurrentProfile()
        if (mounted) {
          setProfile(prof)
          if (consumePendingRecovery()) {
            setEmailScreen({
              kind: 'RESET_PASSWORD',
              status: 'ready',
              email: data.session.user?.email ?? prof?.email ?? null
            })
          }
        }
      }
      if (mounted) setLoading(false)
    }

    void processInitialAuth()

    const { data: sub } = supabase.auth.onAuthStateChange((event, session) => {
      if (event === 'PASSWORD_RECOVERY') {
        consumePendingRecovery()
        setEmailScreen({
          kind: 'RESET_PASSWORD',
          status: 'ready',
          email: session?.user?.email ?? null
        })
      }
      if (session) {
        void pontoRepo.loadCurrentProfile().then((prof) => {
          if (mounted) {
            setProfile(prof)
            setLoading(false)
            if (consumePendingRecovery()) {
              setEmailScreen({
                kind: 'RESET_PASSWORD',
                status: 'ready',
                email: session.user?.email ?? prof?.email ?? null
              })
            }
          }
        })
      } else if (mounted) {
        setProfile(null)
        setLoading(false)
      }
    })

    return () => {
      mounted = false
      sub.subscription.unsubscribe()
    }
  }, [])

  if (loading) {
    return (
      <div className="min-h-screen bg-[#F8FAFC] dark:bg-[#0B1120] flex items-center justify-center">
        <div className="flex flex-col items-center gap-4">
          <div className="w-14 h-14 rounded-2xl bg-[#2563EB] text-white flex items-center justify-center shadow-md">
            <Clock className="w-7 h-7" />
          </div>
          <p className="text-sm font-semibold text-[#475569] dark:text-[#94A3B8]">
            Verificando sessão…
          </p>
        </div>
      </div>
    )
  }

  if (emailScreen.kind === 'CONFIRM_EMAIL') {
    return (
      <ConfirmEmailPage
        status={emailScreen.status}
        email={emailScreen.email ?? profile?.email ?? null}
        errorMessage={emailScreen.errorMessage}
        hasActiveSession={Boolean(profile)}
        theme={theme}
        onToggleTheme={handleToggleTheme}
        onContinueToApp={() => setEmailScreen({ kind: 'NONE' })}
        onBackToLogin={() => setEmailScreen({ kind: 'NONE' })}
      />
    )
  }

  if (emailScreen.kind === 'RESET_PASSWORD') {
    return (
      <ResetPasswordPage
        status={emailScreen.status}
        email={emailScreen.email ?? profile?.email ?? null}
        errorMessage={emailScreen.errorMessage}
        hasActiveSession={Boolean(profile)}
        theme={theme}
        onToggleTheme={handleToggleTheme}
        onCompleted={() =>
          setEmailScreen((prev) =>
            prev.kind === 'RESET_PASSWORD'
              ? { kind: 'RESET_PASSWORD', status: 'success', email: prev.email }
              : { kind: 'RESET_PASSWORD', status: 'success' }
          )
        }
        onContinueToApp={() => setEmailScreen({ kind: 'NONE' })}
        onBackToLogin={() => setEmailScreen({ kind: 'NONE' })}
        onBeforeRequestNewLink={markPendingRecovery}
      />
    )
  }

  if (!profile) {
    return (
      <AuthPage
        theme={theme}
        onToggleTheme={handleToggleTheme}
        onBeforeRecovery={markPendingRecovery}
        onPendingEmailConfirmation={(targetEmail) =>
          setEmailScreen({
            kind: 'CONFIRM_EMAIL',
            status: 'pending',
            email: targetEmail
          })
        }
      />
    )
  }

  return (
    <AppShell
      initialProfile={profile}
      theme={theme}
      onToggleTheme={handleToggleTheme}
      onSignedOut={() => setProfile(null)}
    />
  )
}

export default App
