import { useState, type FormEvent } from "react";
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Eye,
  EyeOff,
  IdCard,
  Lock,
  LogIn,
  Mail,
  Moon,
  Smartphone,
  Sparkles,
  Sun,
  User,
} from "lucide-react";
import {
  digitsOnlyCpf,
  formatCpf,
  isValidCpf,
  maskedCpfCursorOffset,
} from "../lib/cpfUtils";
import { supabase } from "../lib/supabase";
import type { ThemeMode } from "../lib/theme";

type AuthMode = "LOGIN" | "SIGN_UP";

interface AuthPageProps {
  theme: ThemeMode;
  onToggleTheme: () => void;
  onBeforeRecovery?: () => void;
  onPasswordRecoveryStarted?: () => void;
  onPendingEmailConfirmation?: (email: string) => void;
}

function friendlyAuthError(err: unknown): string {
  const raw = err instanceof Error ? err.message : String(err ?? "");
  const lower = raw.toLowerCase();
  if (lower.includes("invalid login credentials"))
    return "E-mail ou senha incorretos.";
  if (lower.includes("email not confirmed")) {
    return "E-mail ainda não confirmado. Confira sua caixa de entrada/spam e clique no link de confirmação.";
  }
  if (lower.includes("rate limit") || raw.includes("429")) {
    return "Limite de envios de e-mail atingido. Aguarde alguns minutos e tente novamente.";
  }
  if (
    lower.includes("already registered") ||
    lower.includes("already exists")
  ) {
    return "Este e-mail já está cadastrado.";
  }
  if (lower.includes("failed to fetch") || lower.includes("network")) {
    return "Sem conexão com a internet. Verifique sua rede.";
  }
  return raw ? raw.slice(0, 200) : "Erro inesperado de autenticação.";
}

export function AuthPage({
  theme,
  onToggleTheme,
  onBeforeRecovery,
  onPasswordRecoveryStarted,
  onPendingEmailConfirmation,
}: AuthPageProps) {
  const [mode, setMode] = useState<AuthMode>("LOGIN");
  const [fullName, setFullName] = useState("");
  const [cpfDigits, setCpfDigits] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);
  const [pendingConfirmEmail, setPendingConfirmEmail] = useState<string | null>(
    null,
  );

  const [showForgotModal, setShowForgotModal] = useState(false);
  const [resetEmail, setResetEmail] = useState("");
  const [hasRecoveryCode, setHasRecoveryCode] = useState(false);
  const [recoveryCode, setRecoveryCode] = useState("");

  const formattedCpf = formatCpf(cpfDigits);
  const cpfComplete = cpfDigits.length === 11;
  const cpfValid = isValidCpf(cpfDigits);
  const passwordsMismatch =
    confirmPassword.length > 0 && confirmPassword !== password;

  function handleCpfChange(e: React.ChangeEvent<HTMLInputElement>) {
    const el = e.target;
    const sel = el.selectionStart ?? el.value.length;
    const digits = digitsOnlyCpf(el.value);
    const nextCursor = maskedCpfCursorOffset(el.value, sel);
    setCpfDigits(digits);
    setErrorMsg(null);
    requestAnimationFrame(() => {
      el.setSelectionRange(nextCursor, nextCursor);
    });
  }

  async function handleGoogleSignIn() {
    setIsSubmitting(true);
    setErrorMsg(null);
    setInfoMsg(null);
    try {
      const { error } = await supabase.auth.signInWithOAuth({
        provider: "google",
        options: { redirectTo: window.location.origin },
      });
      if (error) throw error;
    } catch (err) {
      setErrorMsg(
        `Não foi possível iniciar o login com Google: ${friendlyAuthError(err)}`,
      );
      setIsSubmitting(false);
    }
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setErrorMsg(null);
    setInfoMsg(null);

    const cleanEmail = email.trim();
    if (mode === "LOGIN") {
      if (!cleanEmail || !cleanEmail.includes("@")) {
        setErrorMsg("Informe um e-mail válido.");
        return;
      }
      if (password.length < 6) {
        setErrorMsg("A senha deve ter pelo menos 6 caracteres.");
        return;
      }
      setIsSubmitting(true);
      try {
        const { error } = await supabase.auth.signInWithPassword({
          email: cleanEmail,
          password,
        });
        if (error) throw error;
      } catch (err) {
        const msg = friendlyAuthError(err);
        if (msg.toLowerCase().includes("confirmado")) {
          setPendingConfirmEmail(cleanEmail);
        }
        setErrorMsg(msg);
      } finally {
        setIsSubmitting(false);
      }
      return;
    }

    const cleanName = fullName.trim();
    if (cleanName.length < 3 || !cleanName.includes(" ")) {
      setErrorMsg("Informe seu nome completo.");
      return;
    }
    if (cpfDigits.length > 0 && !cpfValid) {
      setErrorMsg("CPF inválido. Informe os 11 dígitos ou deixe em branco.");
      return;
    }
    if (!cleanEmail || !cleanEmail.includes("@")) {
      setErrorMsg("Informe um e-mail válido.");
      return;
    }
    if (password.length < 6) {
      setErrorMsg("A senha deve ter no mínimo 6 caracteres.");
      return;
    }
    if (password !== confirmPassword) {
      setErrorMsg("As senhas não coincidem.");
      return;
    }

    setIsSubmitting(true);
    try {
      const signUpPromise = supabase.auth.signUp({
        email: cleanEmail,
        password,
        options: {
          emailRedirectTo: window.location.origin,
          data: {
            full_name: cleanName,
            cpf: cpfDigits.length > 0 ? formatCpf(cpfDigits) : "",
          },
        },
      });
      const timeoutPromise = new Promise<never>((_, reject) => {
        window.setTimeout(
          () =>
            reject(
              new Error(
                "O servidor demorou para responder. Verifique sua conexão e tente novamente.",
              ),
            ),
          20_000,
        );
      });
      const { data, error } = await Promise.race([
        signUpPromise,
        timeoutPromise,
      ]);
      if (error) throw error;
      if (!data.session) {
        setPendingConfirmEmail(cleanEmail);
        if (onPendingEmailConfirmation) {
          onPendingEmailConfirmation(cleanEmail);
          return;
        }
        setInfoMsg(
          `Conta criada para ${cleanEmail}! Confira sua caixa de entrada e spam e clique no link de confirmação.`,
        );
      }
    } catch (err) {
      setErrorMsg(friendlyAuthError(err));
    } finally {
      setIsSubmitting(false);
    }
  }

  async function handleResendConfirmation(targetEmail: string) {
    setIsSubmitting(true);
    setErrorMsg(null);
    try {
      const { error } = await supabase.auth.resend({
        type: "signup",
        email: targetEmail.trim(),
        options: { emailRedirectTo: window.location.origin },
      });
      if (error) throw error;
      setInfoMsg(`Novo e-mail de confirmação solicitado para ${targetEmail}.`);
    } catch (err) {
      setErrorMsg(friendlyAuthError(err));
    } finally {
      setIsSubmitting(false);
    }
  }

  async function handleForgotSubmit() {
    const clean = resetEmail.trim();
    if (!clean.includes("@")) return;
    setIsSubmitting(true);
    setErrorMsg(null);
    setInfoMsg(null);
    try {
      if (hasRecoveryCode) {
        onBeforeRecovery?.();
        const { error } = await supabase.auth.verifyOtp({
          email: clean,
          token: recoveryCode.trim(),
          type: "recovery",
        });
        if (error) throw error;
        setShowForgotModal(false);
        onPasswordRecoveryStarted?.();
      } else {
        onBeforeRecovery?.();
        const { error } = await supabase.auth.resetPasswordForEmail(clean, {
          redirectTo: window.location.origin,
        });
        if (error) throw error;
        setShowForgotModal(false);
        setInfoMsg(
          `Link de recuperação enviado para ${clean}. Verifique sua caixa de entrada e spam.`,
        );
      }
    } catch (err) {
      setErrorMsg(friendlyAuthError(err));
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <div className="min-h-screen bg-[#F8FAFC] dark:bg-[#0B1120] text-[#1E293B] dark:text-[#F1F5F9] flex flex-col lg:flex-row">
      {/* Left Branded Executive Hero */}
      <aside className="hero-gradient text-white lg:w-[46%] xl:w-[44%] p-8 lg:p-12 flex flex-col justify-between">
        <div className="space-y-8">
          <div className="flex items-center gap-3.5">
            <div className="w-12 h-12 rounded-2xl glass-panel flex items-center justify-center shrink-0">
              <Clock className="w-6 h-6 text-white" />
            </div>
            <div>
              <h1 className="text-2xl font-extrabold tracking-tight">
                ControlePontoHC
              </h1>
              <p className="text-sm text-blue-100">
                Jornada, banco de horas e férias
              </p>
            </div>
          </div>

          <div className="space-y-4 max-w-md">
            <h2 className="text-3xl lg:text-4xl font-bold leading-tight">
              Seu controle de ponto sincronizado no celular e no computador.
            </h2>
            <p className="text-blue-100/90 text-sm lg:text-base leading-relaxed">
              Registre batidas diárias com limite de 10h, importe relatórios da
              catraca em CSV, acompanhe feriados BR/SP e exporte sua planilha
              oficial em Excel sem perder o layout.
            </p>
          </div>

          <div className="hidden lg:grid gap-3 max-w-md">
            <div className="glass-panel rounded-xl p-4 flex items-start gap-3">
              <Sparkles className="w-5 h-5 text-amber-300 shrink-0 mt-0.5" />
              <div className="text-sm">
                <p className="font-semibold">
                  Importação direta da catraca (.csv)
                </p>
                <p className="text-blue-100/80 text-xs mt-0.5">
                  Consolida automaticamente a primeira entrada e a última saída
                  de cada dia.
                </p>
              </div>
            </div>
            <div className="glass-panel rounded-xl p-4 flex items-start gap-3">
              <Smartphone className="w-5 h-5 text-emerald-300 shrink-0 mt-0.5" />
              <div className="text-sm">
                <p className="font-semibold">Mesma conta do app Android</p>
                <p className="text-blue-100/80 text-xs mt-0.5">
                  Todas as marcações, férias e feriados editados aparecem nos
                  dois dispositivos.
                </p>
              </div>
            </div>
          </div>
        </div>

        <p className="hidden lg:block text-xs text-blue-100/75 mt-8">
          Design System Ponto · Fuso horário local e feriados Brasil / São Paulo
        </p>
      </aside>

      {/* Right Auth Form Card */}
      <main className="flex-1 flex flex-col items-center justify-center p-5 sm:p-8 lg:p-12 relative">
        <div className="w-full max-w-md flex justify-end mb-3">
          <button
            type="button"
            onClick={onToggleTheme}
            title={
              theme === "dark"
                ? "Mudar para tema claro"
                : "Mudar para tema escuro"
            }
            className="h-9 px-3 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#111827] text-[#475569] dark:text-[#CBD5E1] text-xs font-semibold flex items-center gap-1.5 hover:bg-slate-50 dark:hover:bg-[#1E293B] transition-colors"
          >
            {theme === "dark" ? (
              <Sun className="w-4 h-4 text-amber-400" />
            ) : (
              <Moon className="w-4 h-4" />
            )}
            <span>{theme === "dark" ? "Tema claro" : "Tema escuro"}</span>
          </button>
        </div>
        <div className="w-full max-w-md bg-white dark:bg-[#111827] border border-[#E2E8F0] dark:border-[#1E293B] rounded-2xl shadow-lg p-6 sm:p-8 space-y-5">
          {/* Segmented Tabs */}
          <div className="grid grid-cols-2 gap-1 bg-[#E9EFF8] dark:bg-[#0F172A] p-1 rounded-xl border border-[#E2E8F0] dark:border-[#1E293B]">
            {(["LOGIN", "SIGN_UP"] as AuthMode[]).map((tab) => {
              const active = mode === tab;
              return (
                <button
                  key={tab}
                  type="button"
                  disabled={isSubmitting}
                  onClick={() => {
                    setMode(tab);
                    setErrorMsg(null);
                    setInfoMsg(null);
                  }}
                  className={`h-11 rounded-lg text-sm font-semibold transition-all duration-200 ${
                    active
                      ? "bg-white dark:bg-[#1E293B] text-[#2563EB] dark:text-[#60A5FA] shadow-sm font-bold"
                      : "text-[#475569] dark:text-[#94A3B8] hover:text-[#1E293B] dark:hover:text-white"
                  }`}
                >
                  {tab === "LOGIN" ? "Entrar" : "Criar conta"}
                </button>
              );
            })}
          </div>

          {errorMsg && (
            <div
              role="alert"
              className="flex flex-col gap-2 p-3.5 rounded-xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-900/60 text-red-800 dark:text-red-300 text-sm"
            >
              <div className="flex items-start gap-2.5">
                <AlertTriangle className="w-5 h-5 shrink-0 mt-0.5 text-[#DC2626] dark:text-red-400" />
                <span>{errorMsg}</span>
              </div>
              {pendingConfirmEmail && onPendingEmailConfirmation && (
                <button
                  type="button"
                  onClick={() =>
                    onPendingEmailConfirmation(pendingConfirmEmail)
                  }
                  className="self-start ml-7 text-xs font-bold underline hover:opacity-80"
                >
                  Abrir tela de confirmação de e-mail
                </button>
              )}
            </div>
          )}

          {infoMsg && (
            <div className="p-3.5 rounded-xl bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-900/60 text-emerald-900 dark:text-emerald-300 text-sm space-y-2">
              <div className="flex items-start gap-2.5">
                <CheckCircle2 className="w-5 h-5 shrink-0 mt-0.5 text-emerald-600 dark:text-emerald-400" />
                <span>{infoMsg}</span>
              </div>
              {pendingConfirmEmail && (
                <div className="flex flex-wrap gap-3 pl-7">
                  <button
                    type="button"
                    disabled={isSubmitting}
                    onClick={() =>
                      handleResendConfirmation(pendingConfirmEmail)
                    }
                    className="text-xs font-bold text-emerald-800 dark:text-emerald-300 underline hover:opacity-80"
                  >
                    Reenviar link de confirmação
                  </button>
                </div>
              )}
            </div>
          )}

          {/* Google Sign-In */}
          <button
            type="button"
            disabled={isSubmitting}
            onClick={handleGoogleSignIn}
            className="w-full h-12 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#0F172A] hover:bg-slate-50 dark:hover:bg-[#1E293B] transition-colors flex items-center justify-center gap-2.5 text-sm font-semibold text-[#1E293B] dark:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
          >
            <svg className="w-5 h-5" viewBox="0 0 24 24" aria-hidden="true">
              <path
                fill="#4285F4"
                d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
              />
              <path
                fill="#34A853"
                d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
              />
              <path
                fill="#FBBC05"
                d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l2.85-2.22.81-.62z"
              />
              <path
                fill="#EA4335"
                d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z"
              />
            </svg>
            Continuar com conta Google
          </button>

          <div className="flex items-center gap-3">
            <div className="h-px flex-1 bg-[#E2E8F0] dark:bg-[#1E293B]" />
            <span className="text-xs text-[#475569] dark:text-[#94A3B8]">
              ou com e-mail e senha
            </span>
            <div className="h-px flex-1 bg-[#E2E8F0] dark:bg-[#1E293B]" />
          </div>

          <form onSubmit={handleSubmit} className="space-y-4">
            {mode === "SIGN_UP" && (
              <>
                <div>
                  <label
                    htmlFor="auth-name"
                    className="block text-xs font-semibold text-[#475569] dark:text-[#94A3B8] mb-1.5"
                  >
                    Nome completo
                  </label>
                  <div className="relative">
                    <User className="w-4 h-4 text-[#475569] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      id="auth-name"
                      type="text"
                      value={fullName}
                      onChange={(e) => {
                        setFullName(e.target.value);
                        setErrorMsg(null);
                      }}
                      placeholder="Ex.: Maria Silva Santos"
                      className="w-full h-11 pl-10 pr-3.5 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] focus:border-[#2563EB] focus:outline-none focus:ring-2 focus:ring-[#2563EB]/20"
                    />
                  </div>
                </div>

                <div>
                  <label
                    htmlFor="auth-cpf"
                    className="flex items-center justify-between text-xs font-semibold text-[#475569] dark:text-[#94A3B8] mb-1.5"
                  >
                    <span>CPF</span>
                    <span className="px-2 py-0.5 rounded-full text-[11px] font-medium bg-slate-100 dark:bg-[#1E293B] text-[#64748B] dark:text-[#94A3B8]">
                      Opcional
                    </span>
                  </label>
                  <div className="relative">
                    <IdCard className="w-4 h-4 text-[#475569] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      id="auth-cpf"
                      type="text"
                      inputMode="numeric"
                      value={formattedCpf}
                      onChange={handleCpfChange}
                      placeholder="000.000.000-00 (opcional)"
                      className={`w-full h-11 pl-10 pr-10 rounded-xl border bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] tabular-nums focus:outline-none focus:ring-2 ${
                        cpfComplete && !cpfValid
                          ? "border-[#DC2626] focus:border-[#DC2626] focus:ring-red-200 dark:focus:ring-red-900/40"
                          : "border-[#E2E8F0] dark:border-[#334155] focus:border-[#2563EB] focus:ring-[#2563EB]/20"
                      }`}
                    />
                    {cpfComplete && (
                      <span className="absolute right-3 top-1/2 -translate-y-1/2">
                        {cpfValid ? (
                          <CheckCircle2 className="w-4 h-4 text-emerald-600" />
                        ) : (
                          <AlertTriangle className="w-4 h-4 text-[#DC2626]" />
                        )}
                      </span>
                    )}
                  </div>
                  {cpfComplete && !cpfValid ? (
                    <p className="text-xs text-[#DC2626] mt-1">
                      CPF inválido. Confira os dígitos informados ou deixe em
                      branco.
                    </p>
                  ) : (
                    <p className="text-[11px] text-[#64748B] dark:text-[#94A3B8] mt-1">
                      Opcional — usado apenas para filtrar seu registro na
                      importação da catraca.
                    </p>
                  )}
                </div>
              </>
            )}

            <div>
              <label
                htmlFor="auth-email"
                className="block text-xs font-semibold text-[#475569] dark:text-[#94A3B8] mb-1.5"
              >
                E-mail
              </label>
              <div className="relative">
                <Mail className="w-4 h-4 text-[#475569] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  id="auth-email"
                  type="email"
                  autoComplete="email"
                  value={email}
                  onChange={(e) => {
                    setEmail(e.target.value);
                    setErrorMsg(null);
                  }}
                  placeholder="seu.email@exemplo.com"
                  className="w-full h-11 pl-10 pr-3.5 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] focus:border-[#2563EB] focus:outline-none focus:ring-2 focus:ring-[#2563EB]/20"
                />
              </div>
            </div>

            <div>
              <label
                htmlFor="auth-password"
                className="block text-xs font-semibold text-[#475569] dark:text-[#94A3B8] mb-1.5"
              >
                Senha
              </label>
              <div className="relative">
                <Lock className="w-4 h-4 text-[#475569] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  id="auth-password"
                  type={showPassword ? "text" : "password"}
                  autoComplete={
                    mode === "LOGIN" ? "current-password" : "new-password"
                  }
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    setErrorMsg(null);
                  }}
                  placeholder="Mínimo 6 caracteres"
                  className="w-full h-11 pl-10 pr-11 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] focus:border-[#2563EB] focus:outline-none focus:ring-2 focus:ring-[#2563EB]/20"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  aria-label={showPassword ? "Ocultar senha" : "Mostrar senha"}
                  className="absolute right-1 top-1/2 -translate-y-1/2 w-10 h-10 flex items-center justify-center text-[#475569] dark:text-[#94A3B8] hover:text-[#1E293B] dark:hover:text-white"
                >
                  {showPassword ? (
                    <EyeOff className="w-4 h-4" />
                  ) : (
                    <Eye className="w-4 h-4" />
                  )}
                </button>
              </div>
            </div>

            {mode === "LOGIN" && (
              <div className="flex justify-end">
                <button
                  type="button"
                  onClick={() => {
                    setResetEmail(email);
                    setHasRecoveryCode(false);
                    setRecoveryCode("");
                    setShowForgotModal(true);
                  }}
                  className="text-xs font-semibold text-[#2563EB] dark:text-[#60A5FA] hover:underline"
                >
                  Esqueci minha senha
                </button>
              </div>
            )}

            {mode === "SIGN_UP" && (
              <div>
                <label
                  htmlFor="auth-confirm"
                  className="block text-xs font-semibold text-[#475569] dark:text-[#94A3B8] mb-1.5"
                >
                  Confirmar senha
                </label>
                <div className="relative">
                  <Lock className="w-4 h-4 text-[#475569] dark:text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    id="auth-confirm"
                    type={showConfirmPassword ? "text" : "password"}
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(e) => {
                      setConfirmPassword(e.target.value);
                      setErrorMsg(null);
                    }}
                    placeholder="Repita sua senha"
                    className={`w-full h-11 pl-10 pr-11 rounded-xl border bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white placeholder:text-[#94A3B8] dark:placeholder:text-[#64748B] focus:outline-none focus:ring-2 ${
                      passwordsMismatch
                        ? "border-[#DC2626] focus:border-[#DC2626] focus:ring-red-200 dark:focus:ring-red-900/40"
                        : "border-[#E2E8F0] dark:border-[#334155] focus:border-[#2563EB] focus:ring-[#2563EB]/20"
                    }`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword((v) => !v)}
                    aria-label={
                      showConfirmPassword
                        ? "Ocultar confirmação"
                        : "Mostrar confirmação"
                    }
                    className="absolute right-1 top-1/2 -translate-y-1/2 w-10 h-10 flex items-center justify-center text-[#475569] dark:text-[#94A3B8] hover:text-[#1E293B] dark:hover:text-white"
                  >
                    {showConfirmPassword ? (
                      <EyeOff className="w-4 h-4" />
                    ) : (
                      <Eye className="w-4 h-4" />
                    )}
                  </button>
                </div>
                {passwordsMismatch && (
                  <p className="text-xs text-[#DC2626] dark:text-red-400 mt-1">
                    As senhas não coincidem.
                  </p>
                )}
              </div>
            )}

            <button
              type="submit"
              disabled={isSubmitting}
              className="w-full h-12 rounded-xl bg-[#EA580C] text-white font-bold text-sm hover:opacity-90 transition-all duration-200 flex items-center justify-center gap-2 shadow-sm disabled:opacity-60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
            >
              <LogIn className="w-4 h-4" />
              {isSubmitting
                ? "Processando…"
                : mode === "LOGIN"
                  ? "Entrar na conta"
                  : "Criar minha conta"}
            </button>
          </form>

          <p className="text-xs text-center text-[#475569] dark:text-[#94A3B8] pt-1">
            Seus dados ficam protegidos e sincronizados na nuvem de forma
            segura.
          </p>
        </div>
      </main>

      {/* Forgot Password Modal */}
      {showForgotModal && (
        <div className="fixed inset-0 z-50 bg-black/60 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white dark:bg-[#111827] rounded-2xl max-w-md w-full p-6 shadow-xl border border-[#E2E8F0] dark:border-[#1E293B] space-y-4">
            <h3 className="text-lg font-bold">Recuperar senha</h3>
            <p className="text-xs text-[#475569] dark:text-[#94A3B8]">
              {hasRecoveryCode
                ? "Digite seu e-mail e o código numérico enviado para redefinir sua senha."
                : "Informe o e-mail da sua conta para receber o link ou código de redefinição."}
            </p>
            <input
              type="email"
              value={resetEmail}
              onChange={(e) => setResetEmail(e.target.value)}
              placeholder="seu.email@exemplo.com"
              className="w-full h-11 px-3.5 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white focus:border-[#2563EB] focus:outline-none"
            />
            {hasRecoveryCode && (
              <input
                type="text"
                inputMode="numeric"
                value={recoveryCode}
                onChange={(e) =>
                  setRecoveryCode(e.target.value.replace(/\D/g, "").slice(0, 8))
                }
                placeholder="Código numérico (ex.: 123456)"
                className="w-full h-11 px-3.5 rounded-xl border border-[#E2E8F0] dark:border-[#334155] bg-white dark:bg-[#0F172A] text-sm text-[#1E293B] dark:text-white tabular-nums focus:border-[#2563EB] focus:outline-none"
              />
            )}
            <button
              type="button"
              onClick={() => setHasRecoveryCode((v) => !v)}
              className="text-xs font-semibold text-[#2563EB] dark:text-[#60A5FA] hover:underline"
            >
              {hasRecoveryCode
                ? "Enviar novo link por e-mail"
                : "Já tenho um código"}
            </button>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowForgotModal(false)}
                className="px-4 h-10 rounded-lg text-sm font-semibold text-[#475569] dark:text-[#94A3B8] hover:bg-slate-100 dark:hover:bg-[#1E293B]"
              >
                Cancelar
              </button>
              <button
                type="button"
                disabled={
                  isSubmitting ||
                  !resetEmail.includes("@") ||
                  (hasRecoveryCode && recoveryCode.length < 6)
                }
                onClick={handleForgotSubmit}
                className="px-4 h-10 rounded-lg bg-[#2563EB] text-white text-sm font-semibold hover:bg-blue-700 disabled:opacity-50"
              >
                {hasRecoveryCode ? "Validar código" : "Enviar link"}
              </button>
            </div>
          </div>
        </div>
      )}

    </div>
  );
}
