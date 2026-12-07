package com.example.meuprojeto.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.net.URLDecoder

sealed interface DeepLinkEvent {
    data class Error(val code: String, val description: String) : DeepLinkEvent
    data object PasswordRecovery : DeepLinkEvent
    data object EmailConfirmed : DeepLinkEvent
    data object SessionCallback : DeepLinkEvent
    data object None : DeepLinkEvent
}

/**
 * Analisa deep links recebidos pelo app (ex.: `controlepontohc://login-callback#access_token=...&type=recovery`)
 * sem depender de APIs Android para permitir testes unitários diretos na JVM.
 */
object AuthDeepLinkParser {

    fun parse(uriString: String?): DeepLinkEvent {
        if (uriString.isNullOrBlank()) return DeepLinkEvent.None
        val uri = runCatching { URI(uriString.trim()) }.getOrNull() ?: return DeepLinkEvent.None
        if (!uri.scheme.equals(SupabaseClientProvider.OAUTH_SCHEME, ignoreCase = true)) {
            return DeepLinkEvent.None
        }

        val params = buildMap {
            parseParams(uri.rawQuery, this)
            parseParams(uri.rawFragment, this)
        }

        val error = params["error"]
        val errorCode = params["error_code"]
        if (!error.isNullOrBlank() || !errorCode.isNullOrBlank()) {
            return DeepLinkEvent.Error(
                code = errorCode.orEmpty().ifBlank { error.orEmpty() },
                description = params["error_description"].orEmpty()
            )
        }

        val type = params["type"]?.lowercase()
        val host = uri.host?.lowercase()

        return when {
            type == "recovery" || host == "reset-password" -> DeepLinkEvent.PasswordRecovery
            type == "signup" || type == "email" -> DeepLinkEvent.EmailConfirmed
            params.containsKey("access_token") || params.containsKey("code") -> DeepLinkEvent.SessionCallback
            else -> DeepLinkEvent.None
        }
    }

    private fun parseParams(raw: String?, dest: MutableMap<String, String>) {
        if (raw.isNullOrBlank()) return
        for (pair in raw.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = decode(if (idx >= 0) pair.substring(0, idx) else pair)
            val value = decode(if (idx >= 0) pair.substring(idx + 1) else "")
            if (key.isNotBlank()) {
                dest[key] = value
            }
        }
    }

    private fun decode(value: String): String {
        return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}

/**
 * Barramento simples para entregar eventos de deep link da Activity para o AuthViewModel.
 */
object AuthDeepLinkBus {
    private val _events = MutableStateFlow<DeepLinkEvent?>(null)
    val events: StateFlow<DeepLinkEvent?> = _events.asStateFlow()

    fun emit(event: DeepLinkEvent) {
        if (event != DeepLinkEvent.None) {
            _events.value = event
        }
    }

    fun consume() {
        _events.value = null
    }
}
