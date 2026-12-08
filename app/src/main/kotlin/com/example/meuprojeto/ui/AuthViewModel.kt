package com.example.meuprojeto.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.meuprojeto.data.AuthDeepLinkBus
import com.example.meuprojeto.data.AuthRepository
import com.example.meuprojeto.data.CpfUtils
import com.example.meuprojeto.data.DeepLinkEvent
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.SignUpOutcome
import com.example.meuprojeto.data.UserProfile
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AuthGateStatus {
    LOADING,
    UNAUTHENTICATED,
    AUTHENTICATED
}

data class AuthUiState(
    val status: AuthGateStatus = AuthGateStatus.LOADING,
    val profile: UserProfile = UserProfile(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val pendingConfirmationEmail: String? = null,
    val requiresPasswordReset: Boolean = false,
    val authenticatedBanner: String? = null
)

/**
 * ViewModel responsável pelo ciclo de autenticação (Login, Cadastro, Google OAuth,
 * recuperação de senha, reenvio de confirmação, Perfil e Logout).
 */
class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val authRepository = AuthRepository(application)

    private val _uiState = MutableStateFlow(
        if (authRepository.hasSavedSessionHint()) {
            AuthUiState(
                status = AuthGateStatus.LOADING,
                profile = authRepository.getCachedProfile() ?: UserProfile()
            )
        } else {
            AuthUiState(status = AuthGateStatus.UNAUTHENTICATED)
        }
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var awaitingOAuthCallback: Boolean = false
    private var oauthTimeoutJob: Job? = null

    init {
        viewModelScope.launch {
            AuthDeepLinkBus.events.collect { event ->
                when (event) {
                    is DeepLinkEvent.Error -> {
                        AuthDeepLinkBus.consume()
                        awaitingOAuthCallback = false
                        oauthTimeoutJob?.cancel()
                        val msg = if (event.code.contains("otp_expired", ignoreCase = true) ||
                            event.code.contains("access_denied", ignoreCase = true)
                        ) {
                            "O link do e-mail expirou ou já foi usado. Solicite um novo link ou use o código numérico do e-mail."
                        } else {
                            event.description.ifBlank { "Erro ao validar o link de autenticação." }
                        }
                        _uiState.value = _uiState.value.copy(
                            status = AuthGateStatus.UNAUTHENTICATED,
                            isSubmitting = false,
                            errorMessage = msg
                        )
                    }
                    DeepLinkEvent.PasswordRecovery -> {
                        AuthDeepLinkBus.consume()
                        _uiState.value = _uiState.value.copy(requiresPasswordReset = true)
                    }
                    DeepLinkEvent.EmailConfirmed -> {
                        AuthDeepLinkBus.consume()
                        _uiState.value = _uiState.value.copy(
                            authenticatedBanner = "E-mail confirmado com sucesso! Bem-vindo ao ControlePontoHC."
                        )
                    }
                    DeepLinkEvent.SessionCallback -> {
                        AuthDeepLinkBus.consume()
                        awaitingOAuthCallback = true
                        oauthTimeoutJob?.cancel()
                        _uiState.value = _uiState.value.copy(
                            status = AuthGateStatus.LOADING,
                            errorMessage = null
                        )
                        oauthTimeoutJob = viewModelScope.launch {
                            delay(6_000L)
                            if (awaitingOAuthCallback && _uiState.value.status != AuthGateStatus.AUTHENTICATED) {
                                awaitingOAuthCallback = false
                                _uiState.value = _uiState.value.copy(
                                    status = AuthGateStatus.UNAUTHENTICATED,
                                    isSubmitting = false,
                                    errorMessage = "Não foi possível concluir o login com Google. Tente novamente."
                                )
                            }
                        }
                    }
                    DeepLinkEvent.None, null -> Unit
                }
            }
        }

        viewModelScope.launch {
            authRepository.sessionStatus.collect { sessionStatus ->
                when (sessionStatus) {
                    is SessionStatus.Authenticated -> {
                        awaitingOAuthCallback = false
                        oauthTimeoutJob?.cancel()
                        authRepository.markActiveSession()
                        val profile = authRepository.loadCurrentProfile()
                        val shouldReset = _uiState.value.requiresPasswordReset ||
                            authRepository.consumePendingPasswordRecovery()
                        _uiState.value = _uiState.value.copy(
                            status = AuthGateStatus.AUTHENTICATED,
                            profile = profile,
                            isSubmitting = false,
                            errorMessage = null,
                            pendingConfirmationEmail = null,
                            requiresPasswordReset = shouldReset
                        )
                    }
                    is SessionStatus.NotAuthenticated -> {
                        if (sessionStatus.isSignOut) {
                            awaitingOAuthCallback = false
                            oauthTimeoutJob?.cancel()
                            authRepository.clearActiveSession()
                            _uiState.value = _uiState.value.copy(
                                status = AuthGateStatus.UNAUTHENTICATED,
                                profile = UserProfile(),
                                isSubmitting = false
                            )
                        } else if (!awaitingOAuthCallback) {
                            authRepository.clearActiveSession()
                            _uiState.value = _uiState.value.copy(
                                status = AuthGateStatus.UNAUTHENTICATED,
                                profile = UserProfile(),
                                isSubmitting = false
                            )
                        }
                    }
                    is SessionStatus.Initializing -> {
                        if (authRepository.hasSavedSessionHint() || awaitingOAuthCallback) {
                            _uiState.value = _uiState.value.copy(status = AuthGateStatus.LOADING)
                        }
                    }
                    else -> {
                        _uiState.value = _uiState.value.copy(isSubmitting = false)
                    }
                }
            }
        }
    }

    fun clearFeedback() {
        _uiState.value = _uiState.value.copy(errorMessage = null, infoMessage = null)
    }

    fun signInWithEmail(email: String, password: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _uiState.value = _uiState.value.copy(errorMessage = "Informe um e-mail válido.")
            return
        }
        if (password.length < 6) {
            _uiState.value = _uiState.value.copy(errorMessage = "A senha deve ter pelo menos 6 caracteres.")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, infoMessage = null)
            val result = runCatching { authRepository.signInWithEmail(cleanEmail, password) }
            result.onSuccess { profile ->
                _uiState.value = _uiState.value.copy(
                    status = AuthGateStatus.AUTHENTICATED,
                    profile = profile,
                    isSubmitting = false,
                    errorMessage = null,
                    pendingConfirmationEmail = null
                )
            }.onFailure { err ->
                val needsConfirm = err.localizedMessage.orEmpty().contains("Email not confirmed", ignoreCase = true)
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = friendlyAuthError(err),
                    pendingConfirmationEmail = if (needsConfirm) cleanEmail else _uiState.value.pendingConfirmationEmail
                )
            }
        }
    }

    fun signUpWithEmail(
        fullName: String,
        cpf: String,
        email: String,
        password: String,
        confirmPassword: String
    ) {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()

        val validationError = when {
            cleanName.length < 3 || !cleanName.contains(" ") -> "Informe seu nome completo."
            cpf.isNotBlank() && !CpfUtils.isValid(cpf) -> "CPF inválido. Informe os 11 dígitos ou deixe em branco."
            cleanEmail.isBlank() || !cleanEmail.contains("@") -> "Informe um e-mail válido."
            password.length < 6 -> "A senha deve ter no mínimo 6 caracteres."
            password != confirmPassword -> "As senhas não coincidem."
            else -> null
        }

        if (validationError != null) {
            _uiState.value = _uiState.value.copy(errorMessage = validationError)
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, infoMessage = null)
            val result = runCatching {
                authRepository.signUpWithEmail(cleanName, cpf, cleanEmail, password)
            }
            result.onSuccess { outcome ->
                when (outcome) {
                    is SignUpOutcome.Authenticated -> {
                        _uiState.value = _uiState.value.copy(
                            status = AuthGateStatus.AUTHENTICATED,
                            profile = outcome.profile,
                            isSubmitting = false,
                            pendingConfirmationEmail = null
                        )
                    }
                    is SignUpOutcome.ConfirmationRequired -> {
                        _uiState.value = _uiState.value.copy(
                            isSubmitting = false,
                            pendingConfirmationEmail = outcome.email,
                            infoMessage = "Conta criada para ${outcome.email}! Confira sua caixa de entrada e spam. " +
                                "Se o e-mail não chegar, verifique o limite de envio SMTP do Supabase ou desative \"Confirm email\" no painel."
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = friendlyAuthError(err)
                )
            }
        }
    }

    fun resetPassword(email: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _uiState.value = _uiState.value.copy(errorMessage = "Informe um e-mail válido para recuperar a senha.")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, infoMessage = null)
            val result = runCatching { authRepository.resetPasswordForEmail(cleanEmail) }
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    infoMessage = "Link de recuperação enviado para $cleanEmail. Verifique sua caixa de entrada e spam."
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = friendlyAuthError(err)
                )
            }
        }
    }

    fun resendConfirmation(email: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, infoMessage = null)
            val result = runCatching { authRepository.resendConfirmationEmail(cleanEmail) }
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    infoMessage = "Novo e-mail de confirmação solicitado para $cleanEmail."
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = friendlyAuthError(err)
                )
            }
        }
    }

    fun verifySignupCode(email: String, code: String) {
        val cleanEmail = email.trim()
        val cleanCode = code.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _uiState.value = _uiState.value.copy(errorMessage = "Informe um e-mail válido.")
            return
        }
        if (cleanCode.length < 6) {
            _uiState.value = _uiState.value.copy(errorMessage = "Informe o código numérico recebido no e-mail.")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, infoMessage = null)
            val result = runCatching { authRepository.verifySignupOtp(cleanEmail, cleanCode) }
            result.onSuccess { profile ->
                _uiState.value = _uiState.value.copy(
                    status = AuthGateStatus.AUTHENTICATED,
                    profile = profile,
                    isSubmitting = false,
                    pendingConfirmationEmail = null,
                    authenticatedBanner = "E-mail confirmado com sucesso! Bem-vindo ao ControlePontoHC."
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = friendlyAuthError(err)
                )
            }
        }
    }

    fun verifyRecoveryCode(email: String, code: String) {
        val cleanEmail = email.trim()
        val cleanCode = code.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _uiState.value = _uiState.value.copy(errorMessage = "Informe um e-mail válido.")
            return
        }
        if (cleanCode.length < 6) {
            _uiState.value = _uiState.value.copy(errorMessage = "Informe o código numérico recebido no e-mail.")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, infoMessage = null)
            val result = runCatching { authRepository.verifyRecoveryOtp(cleanEmail, cleanCode) }
            result.onSuccess {
                val profile = authRepository.loadCurrentProfile()
                _uiState.value = _uiState.value.copy(
                    status = AuthGateStatus.AUTHENTICATED,
                    profile = profile,
                    isSubmitting = false,
                    requiresPasswordReset = true
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = friendlyAuthError(err)
                )
            }
        }
    }

    fun completePasswordReset(
        newPassword: String,
        confirmPassword: String,
        onError: (String) -> Unit
    ) {
        if (newPassword.length < 6) {
            onError("A nova senha deve ter no mínimo 6 caracteres.")
            return
        }
        if (newPassword != confirmPassword) {
            onError("As senhas não coincidem.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true)
            val result = runCatching { authRepository.updatePassword(newPassword) }
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    requiresPasswordReset = false,
                    authenticatedBanner = "Nova senha salva com sucesso!"
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(isSubmitting = false)
                onError("Erro ao redefinir senha: ${friendlyAuthError(err)}")
            }
        }
    }

    fun dismissPasswordReset() {
        _uiState.value = _uiState.value.copy(requiresPasswordReset = false)
    }

    fun consumeAuthenticatedBanner() {
        _uiState.value = _uiState.value.copy(authenticatedBanner = null)
    }

    fun updatePassword(
        newPassword: String,
        confirmPassword: String,
        onComplete: (String) -> Unit
    ) {
        if (newPassword.length < 6) {
            onComplete("A nova senha deve ter no mínimo 6 caracteres.")
            return
        }
        if (newPassword != confirmPassword) {
            onComplete("As senhas não coincidem.")
            return
        }
        viewModelScope.launch {
            val result = runCatching { authRepository.updatePassword(newPassword) }
            result.onSuccess {
                onComplete("Senha atualizada com sucesso!")
            }.onFailure { err ->
                onComplete("Erro ao alterar senha: ${friendlyAuthError(err)}")
            }
        }
    }

    fun signInWithGoogle() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, errorMessage = null, infoMessage = null)
            val result = runCatching { authRepository.signInWithGoogle() }
            result.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    errorMessage = "Não foi possível iniciar o login com Google: ${friendlyAuthError(err)}"
                )
            }
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(isSubmitting = false)
            }
        }
    }

    fun updateProfile(
        fullName: String,
        cpf: String,
        defaults: DefaultTimes,
        annualVacationDays: Int,
        onComplete: (String) -> Unit
    ) {
        val cleanName = fullName.trim()
        if (cleanName.length < 3) {
            onComplete("Informe um nome válido.")
            return
        }
        if (cpf.isNotBlank() && !CpfUtils.isValid(cpf)) {
            onComplete("CPF inválido.")
            return
        }

        viewModelScope.launch {
            val updated = authRepository.updateProfile(
                profile = _uiState.value.profile.copy(fullName = cleanName, cpf = cpf),
                defaults = defaults,
                annualVacationDays = annualVacationDays
            )
            _uiState.value = _uiState.value.copy(profile = updated)
            onComplete("Perfil atualizado com sucesso.")
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            _uiState.value = AuthUiState(status = AuthGateStatus.UNAUTHENTICATED)
        }
    }

    private fun friendlyAuthError(err: Throwable): String {
        val raw = err.localizedMessage.orEmpty()
        return when {
            raw.contains("Invalid login credentials", ignoreCase = true) ->
                "E-mail ou senha incorretos."
            raw.contains("Email not confirmed", ignoreCase = true) ->
                "E-mail ainda não confirmado. Confira sua caixa de entrada/spam ou reenvie a confirmação."
            raw.contains("rate limit", ignoreCase = true) || raw.contains("429") ->
                "Limite de envios de e-mail do Supabase atingido (2/hora no plano padrão). Aguarde ou configure SMTP próprio / desative confirmação de e-mail no painel."
            raw.contains("already registered", ignoreCase = true) || raw.contains("already exists", ignoreCase = true) ->
                "Este e-mail já está cadastrado."
            raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("Failed to connect", ignoreCase = true) ->
                "Sem conexão com a internet. Verifique sua rede."
            raw.isNotBlank() -> raw.take(200)
            else -> "Erro inesperado de autenticação."
        }
    }
}
