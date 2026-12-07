package com.example.meuprojeto.data

import com.example.meuprojeto.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest

/**
 * Instância singleton do cliente Supabase configurada com Auth (E-mail, Recuperação e Google OAuth) e Postgrest.
 */
object SupabaseClientProvider {
    const val OAUTH_SCHEME = "controlepontohc"
    const val OAUTH_HOST = "login-callback"
    const val CALLBACK_URL = "$OAUTH_SCHEME://$OAUTH_HOST"

    val client: SupabaseClient by lazy {
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_KEY
        ) {
            install(Auth) {
                flowType = FlowType.IMPLICIT
                scheme = OAUTH_SCHEME
                host = OAUTH_HOST
            }
            install(Postgrest)
        }
    }
}
