package com.example.meuprojeto.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.meuprojeto.MainActivity
import com.example.meuprojeto.R
import com.example.meuprojeto.data.BrazilSpHolidays
import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.PontoRepository
import com.example.meuprojeto.data.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * Recebe o alarme 5 minutos antes da Entrada ou Saída padrão, valida se o dia é útil
 * e se o usuário ainda não preencheu a batida correspondente antes de exibir a notificação,
 * e reagenda o próximo lembrete.
 */
class PontoReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(PontoReminderScheduler.EXTRA_KIND)
            ?: PontoReminderScheduler.KIND_ENTRADA
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!PontoReminderScheduler.isEnabled(context)) {
                    PontoReminderScheduler.cancelAll(context)
                    return@launch
                }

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

                val today = LocalDate.now()
                val isWeekend = today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY
                val month = if (userId.isNotBlank()) repo.load(userId, YearMonth.from(today)) else null
                val record = month?.days?.firstOrNull { it.day == today.dayOfMonth }
                val autoHoliday = BrazilSpHolidays.holidayOn(today)
                val isVac = vacations.any { it.contains(today) }
                val effectiveType = TimeUtils.effectiveDayType(record, autoHoliday, isVac)

                val shouldNotify = !isWeekend && effectiveType == DayType.NORMAL && when (kind) {
                    PontoReminderScheduler.KIND_SAIDA -> record?.saida.isNullOrBlank()
                    else -> record?.entrada.isNullOrBlank()
                }

                if (shouldNotify && hasNotificationPermission(context)) {
                    PontoReminderScheduler.ensureChannel(context)
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val contentPi = PendingIntent.getActivity(
                        context,
                        if (kind == PontoReminderScheduler.KIND_SAIDA) 4202 else 4201,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val (title, body, notifId) = if (kind == PontoReminderScheduler.KIND_SAIDA) {
                        Triple(
                            "Saída em 5 minutos",
                            "Seu horário padrão de saída é às ${defaults.saida}. Não esqueça de registrar o ponto.",
                            4202
                        )
                    } else {
                        Triple(
                            "Entrada em 5 minutos",
                            "Seu horário padrão de entrada é às ${defaults.entrada}. Bom trabalho!",
                            4201
                        )
                    }

                    val notification = NotificationCompat.Builder(context, PontoReminderScheduler.CHANNEL_ID)
                        .setSmallIcon(R.mipmap.ic_launcher)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .setContentIntent(contentPi)
                        .build()

                    runCatching {
                        NotificationManagerCompat.from(context).notify(notifId, notification)
                    }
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

    private fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
