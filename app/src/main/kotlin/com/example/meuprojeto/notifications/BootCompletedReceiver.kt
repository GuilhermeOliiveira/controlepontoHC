package com.example.meuprojeto.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.meuprojeto.data.PontoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reagenda os lembretes diários de Entrada e Saída após reinicialização do aparelho
 * ou atualização do aplicativo.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!PontoReminderScheduler.isEnabled(context)) return@launch
                val userId = PontoReminderScheduler.loadSavedUserId(context)
                val repo = PontoRepository(context)
                val defaults = if (userId.isNotBlank()) {
                    repo.loadDefaults(userId)
                } else {
                    PontoReminderScheduler.loadSavedDefaults(context)
                }
                val vacations = if (userId.isNotBlank()) {
                    repo.loadVacations(userId).periods
                } else {
                    emptyList()
                }
                PontoReminderScheduler.scheduleAll(
                    context = context,
                    userId = userId.ifBlank { null },
                    defaults = defaults,
                    vacations = vacations
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
