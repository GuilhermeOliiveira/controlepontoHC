package com.example.meuprojeto.data

import android.content.Context
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File

sealed interface SignUpOutcome {
    data class Authenticated(val profile: UserProfile) : SignUpOutcome
    data class ConfirmationRequired(val email: String) : SignUpOutcome
}

/**
 * Repositório de autenticação integrado ao Supabase Auth (E-mail/Senha, Google OAuth,
 * recuperação de senha e reenvio de confirmação) com persistência auxiliar em `profiles` e cache local.
 */
class AuthRepository(
    context: Context,
    private val supabase: SupabaseClient = SupabaseClientProvider.client
) {
    private val cacheFile = File(File(context.filesDir, "ponto").apply { mkdirs() }, "current_profile.json")
    private val prefs = context.getSharedPreferences("ponto_auth_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val callbackUrl = SupabaseClientProvider.CALLBACK_URL

    companion object {
        private const val KEY_HAS_ACTIVE_SESSION = "has_active_session"
    }

    @Volatile
    private var profilesTableUnavailable: Boolean = false

    val sessionStatus: StateFlow<SessionStatus>
        get() = supabase.auth.sessionStatus

    fun hasSavedSessionHint(): Boolean =
        prefs.getBoolean(KEY_HAS_ACTIVE_SESSION, false) || readCachedProfile()?.id?.isNotBlank() == true

    fun getCachedProfile(): UserProfile? = readCachedProfile()

    fun markActiveSession() {
        prefs.edit().putBoolean(KEY_HAS_ACTIVE_SESSION, true).apply()
    }

    fun clearActiveSession() {
        prefs.edit().remove(KEY_HAS_ACTIVE_SESSION).apply()
    }

    suspend fun signInWithEmail(email: String, password: String): UserProfile = withContext(Dispatchers.IO) {
        supabase.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        markActiveSession()
        loadCurrentProfile()
    }

    suspend fun signUpWithEmail(
        fullName: String,
        cpf: String,
        email: String,
        password: String
    ): SignUpOutcome = withContext(Dispatchers.IO) {
        val formattedCpf = CpfUtils.format(cpf)
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()

        supabase.auth.signUpWith(Email, redirectUrl = callbackUrl) {
            this.email = cleanEmail
            this.password = password
            data = buildJsonObject {
                put("full_name", cleanName)
                put("cpf", formattedCpf)
            }
        }

        val session = supabase.auth.currentSessionOrNull()
        val user = session?.user
        if (user != null) {
            val profile = UserProfile(
                id = user.id,
                fullName = cleanName,
                cpf = formattedCpf,
                email = user.email ?: cleanEmail,
                provider = "email"
            )
            upsertProfileToCloud(profile, DefaultTimes(), 30)
            saveCachedProfile(profile)
            markActiveSession()
            SignUpOutcome.Authenticated(profile)
        } else {
            SignUpOutcome.ConfirmationRequired(cleanEmail)
        }
    }

    fun markPendingPasswordRecovery() {
        prefs.edit().putLong("pending_recovery_at", System.currentTimeMillis()).apply()
    }

    fun consumePendingPasswordRecovery(): Boolean {
        val ts = prefs.getLong("pending_recovery_at", 0L)
        if (ts <= 0L) return false
        prefs.edit().remove("pending_recovery_at").apply()
        return (System.currentTimeMillis() - ts) in 0L..7_200_000L
    }

    suspend fun resetPasswordForEmail(email: String) = withContext(Dispatchers.IO) {
        markPendingPasswordRecovery()
        supabase.auth.resetPasswordForEmail(
            email = email.trim(),
            redirectUrl = callbackUrl
        )
    }

    suspend fun resendConfirmationEmail(email: String) = withContext(Dispatchers.IO) {
        supabase.auth.resendEmail(
            type = OtpType.Email.SIGNUP,
            email = email.trim()
        )
    }

    suspend fun verifySignupOtp(email: String, token: String): UserProfile = withContext(Dispatchers.IO) {
        supabase.auth.verifyEmailOtp(
            type = OtpType.Email.SIGNUP,
            email = email.trim(),
            token = token.trim()
        )
        markActiveSession()
        loadCurrentProfile()
    }

    suspend fun verifyRecoveryOtp(email: String, token: String) = withContext(Dispatchers.IO) {
        markPendingPasswordRecovery()
        supabase.auth.verifyEmailOtp(
            type = OtpType.Email.RECOVERY,
            email = email.trim(),
            token = token.trim()
        )
    }

    suspend fun updatePassword(newPassword: String) = withContext(Dispatchers.IO) {
        supabase.auth.updateUser {
            password = newPassword
        }
    }

    suspend fun signInWithGoogle() = withContext(Dispatchers.IO) {
        supabase.auth.signInWith(Google, redirectUrl = callbackUrl)
    }

    suspend fun loadCurrentProfile(forceCloudRetry: Boolean = false): UserProfile = withContext(Dispatchers.IO) {
        if (forceCloudRetry) profilesTableUnavailable = false

        val user = supabase.auth.currentUserOrNull()
        if (user == null) {
            return@withContext readCachedProfile() ?: UserProfile()
        }

        val metaName = user.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull
            ?: user.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull
            ?: ""
        val metaCpf = user.userMetadata?.get("cpf")?.jsonPrimitive?.contentOrNull ?: ""
        val provider = user.appMetadata?.get("provider")?.jsonPrimitive?.contentOrNull ?: "email"

        val remoteRow = if (!profilesTableUnavailable) {
            runCatching {
                supabase.from("profiles")
                    .select {
                        filter { eq("id", user.id) }
                    }
                    .decodeSingleOrNull<ProfileRow>()
            }.onFailure { err ->
                if (isMissingTableError(err)) profilesTableUnavailable = true
            }.getOrNull()
        } else {
            null
        }

        val cached = readCachedProfile()?.takeIf { it.id == user.id }

        val profile = UserProfile(
            id = user.id,
            fullName = remoteRow?.fullName?.takeIf { it.isNotBlank() }
                ?: metaName.takeIf { it.isNotBlank() }
                ?: cached?.fullName.orEmpty(),
            cpf = remoteRow?.cpf?.takeIf { it.isNotBlank() }
                ?: metaCpf.takeIf { it.isNotBlank() }
                ?: cached?.cpf.orEmpty(),
            email = user.email ?: remoteRow?.email ?: cached?.email.orEmpty(),
            provider = provider
        )

        if (remoteRow == null && !profilesTableUnavailable && (profile.fullName.isNotBlank() || profile.email.isNotBlank())) {
            upsertProfileToCloud(profile, DefaultTimes(), 30)
        }

        saveCachedProfile(profile)
        markActiveSession()
        profile
    }

    suspend fun updateProfile(
        profile: UserProfile,
        defaults: DefaultTimes,
        annualVacationDays: Int
    ): UserProfile = withContext(Dispatchers.IO) {
        val clean = profile.copy(
            fullName = profile.fullName.trim(),
            cpf = if (profile.cpf.isBlank()) "" else CpfUtils.format(profile.cpf)
        )

        runCatching {
            supabase.auth.updateUser {
                data = buildJsonObject {
                    put("full_name", clean.fullName)
                    put("cpf", clean.cpf)
                }
            }
        }

        profilesTableUnavailable = false
        upsertProfileToCloud(clean, defaults, annualVacationDays)
        saveCachedProfile(clean)
        clean
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        profilesTableUnavailable = false
        clearActiveSession()
        runCatching { supabase.auth.signOut() }
        runCatching { if (cacheFile.exists()) cacheFile.delete() }
    }

    private suspend fun upsertProfileToCloud(
        profile: UserProfile,
        defaults: DefaultTimes,
        annualVacationDays: Int
    ) {
        if (profile.id.isBlank() || profilesTableUnavailable) return
        runCatching {
            supabase.from("profiles").upsert(
                ProfileRow(
                    id = profile.id,
                    fullName = profile.fullName,
                    cpf = profile.cpf,
                    email = profile.email,
                    defaultEntrada = defaults.entrada,
                    defaultAlmocoInicio = defaults.almocoInicio,
                    defaultAlmocoFim = defaults.almocoFim,
                    defaultSaida = defaults.saida,
                    annualVacationDays = annualVacationDays
                )
            )
        }.onFailure { err ->
            if (isMissingTableError(err)) profilesTableUnavailable = true
        }
    }

    private fun isMissingTableError(err: Throwable): Boolean {
        val msg = err.message.orEmpty()
        return msg.contains("404") || msg.contains("PGRST205") || msg.contains("Could not find the table", ignoreCase = true)
    }

    private fun saveCachedProfile(profile: UserProfile) {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeText(json.encodeToString(profile), Charsets.UTF_8)
        }
    }

    private fun readCachedProfile(): UserProfile? {
        if (!cacheFile.exists()) return null
        return runCatching {
            json.decodeFromString<UserProfile>(cacheFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }
}
