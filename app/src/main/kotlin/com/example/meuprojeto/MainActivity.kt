package com.example.meuprojeto

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.meuprojeto.data.AuthDeepLinkBus
import com.example.meuprojeto.data.AuthDeepLinkParser
import com.example.meuprojeto.data.DeepLinkEvent
import com.example.meuprojeto.data.SupabaseClientProvider
import com.example.meuprojeto.ui.ControlePontoApp
import com.example.meuprojeto.ui.theme.MeuProjetoTheme
import io.github.jan.supabase.auth.handleDeeplinks

/**
 * Activity principal do aplicativo ControlePontoHC com suporte a Edge-to-Edge,
 * Jetpack Compose e captura de deep links OAuth/confirmação/recuperação do Supabase.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        handleIncomingIntent(intent)

        enableEdgeToEdge()
        setContent {
            MeuProjetoTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ControlePontoApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val event = AuthDeepLinkParser.parse(intent.dataString)
        if (event is DeepLinkEvent.Error) {
            AuthDeepLinkBus.emit(event)
            return
        }
        if (event != DeepLinkEvent.None) {
            AuthDeepLinkBus.emit(event)
            runCatching { SupabaseClientProvider.client.handleDeeplinks(intent) }
        }
    }
}
