package com.example.meuprojeto.data

import com.example.meuprojeto.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/**
 * Instância singleton do cliente Supabase configurada com Auth (E-mail, Recuperação e Google OAuth) e Postgrest.
 */
object SupabaseClientProvider {
    const val OAUTH_SCHEME = "controlepontohc"
    const val OAUTH_HOST = "login-callback"
    const val CALLBACK_URL = "$OAUTH_SCHEME://$OAUTH_HOST"

    /**
     * Serializador dedicado ao Postgrest: envia sempre todos os campos padrão (ex.: `observacao = ""`,
     * `day_type = "NORMAL"`, `notes = ""`) e `null` explícito para colunas opcionais, evitando erros
     * `23502` (NOT NULL violation) e `PGRST102` (chaves divergentes) em upserts.
     */
    @OptIn(ExperimentalSerializationApi::class)
    internal val postgrestJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
        coerceInputValues = true
    }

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
            install(Postgrest) {
                serializer = KotlinXSerializer(postgrestJson)
            }
        }
    }
}
