package com.example.meuprojeto.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.meuprojeto.data.BrazilSpHolidays
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.data.VacationPeriod
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Agenda notificações locais 5 minutos antes da Entrada padrão e 5 minutos antes da Saída padrão
 * em dias úteis (ignorando fins de semana, feriados BR/SP e períodos de férias).
 */
object PontoReminderScheduler {
    const val CHANNEL_ID = "ponto_reminders"
    const val EXTRA_KIND = "reminder_kind"
    const val KIND_ENTRADA = "ENTRADA"
    const val KIND_SAIDA = "SAIDA"

    private const val PREFS_NAME = "ponto_reminder_prefs"
    private const val KEY_ENABLED = "reminders_enabled"
    private const val KEY_USER_ID = "reminder_user_id"
    private const val KEY_ENTRADA = "reminder_entrada"
    private const val KEY_ALM_INI = "reminder_alm_ini"
    private const val KEY_ALM_FIM = "reminder_alm_fim"
    private const val KEY_SAIDA = "reminder_saida"
    private const val KEY_NOTIF_PROMPTED = "notif_permission_prompted"

    private const val REQ_ENTRADA = 4101
    private const val REQ_SAIDA = 4102
    private const val MINUTES_BEFORE = 5L

    fun computeReminderTime(defaultTime: String, minutesBefore: Long = MINUTES_BEFORE): LocalTime? {
        val parsed = TimeUtils.parse(defaultTime) ?: return null
        return parsed.minusMinutes(minutesBefore)
    }

    fun computeNextTriggerDateTime(
        now: LocalDateTime,
        reminderTime: LocalTime,
        vacations: List<VacationPeriod> = emptyList(),
        isHoliday: (LocalDate) -> Boolean = { BrazilSpHolidays.holidayOn(it) != null }
    ): LocalDateTime {
        var candidateDate = now.toLocalDate()
        val threshold = now.plusSeconds(5)
        for (offset in 0..365) {
            val d = candidateDate.plusDays(offset.toLong())
            val isWeekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
            val isVac = vacations.any { it.contains(d) }
            if (!isWeekend && !isHoliday(d) && !isVac) {
                val dt = LocalDateTime.of(d, reminderTime)
                if (dt.isAfter(threshold)) {
                    return dt
                }
            }
        }
        return LocalDateTime.of(now.toLocalDate().plusDays(1), reminderTime)
    }

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun wasNotificationPermissionPrompted(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_NOTIF_PROMPTED, false)
    }

    fun markNotificationPermissionPrompted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NOTIF_PROMPTED, true)
            .apply()
    }

    fun saveScheduleContext(context: Context, userId: String, defaults: DefaultTimes) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER_ID, userId)
            .putString(KEY_ENTRADA, defaults.entrada)
            .putString(KEY_ALM_INI, defaults.almocoInicio)
            .putString(KEY_ALM_FIM, defaults.almocoFim)
            .putString(KEY_SAIDA, defaults.saida)
            .apply()
    }

    fun loadSavedUserId(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_USER_ID, "")
            .orEmpty()
    }

    fun loadSavedDefaults(context: Context): DefaultTimes {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val base = DefaultTimes()
        return DefaultTimes(
            entrada = prefs.getString(KEY_ENTRADA, base.entrada) ?: base.entrada,
            almocoInicio = prefs.getString(KEY_ALM_INI, base.almocoInicio) ?: base.almocoInicio,
            almocoFim = prefs.getString(KEY_ALM_FIM, base.almocoFim) ?: base.almocoFim,
            saida = prefs.getString(KEY_SAIDA, base.saida) ?: base.saida
        )
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Lembretes de Ponto",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifica 5 minutos antes do horário padrão de entrada e saída."
        }
        nm.createNotificationChannel(channel)
    }

    fun scheduleAll(
        context: Context,
        userId: String? = null,
        defaults: DefaultTimes? = null,
        vacations: List<VacationPeriod> = emptyList()
    ) {
        if (userId != null && defaults != null) {
            saveScheduleContext(context, userId, defaults)
        }
        if (!isEnabled(context)) {
            cancelAll(context)
            return
        }

        ensureChannel(context)
        val resolvedDefaults = defaults ?: loadSavedDefaults(context)
        val now = LocalDateTime.now()

        scheduleKind(context, KIND_ENTRADA, REQ_ENTRADA, resolvedDefaults.entrada, now, vacations)
        scheduleKind(context, KIND_SAIDA, REQ_SAIDA, resolvedDefaults.saida, now, vacations)
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf(KIND_ENTRADA to REQ_ENTRADA, KIND_SAIDA to REQ_SAIDA).forEach { (kind, req) ->
            val pi = buildPendingIntent(context, kind, req)
            runCatching { alarmManager.cancel(pi) }
        }
    }

    private fun scheduleKind(
        context: Context,
        kind: String,
        requestCode: Int,
        defaultTimeStr: String,
        now: LocalDateTime,
        vacations: List<VacationPeriod>
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val reminderTime = computeReminderTime(defaultTimeStr, MINUTES_BEFORE) ?: return
        val triggerDateTime = computeNextTriggerDateTime(now, reminderTime, vacations)
        val triggerMillis = triggerDateTime
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val pi = buildPendingIntent(context, kind, requestCode)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)

        runCatching {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            }
        }.onFailure {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            }
        }
    }

    private fun buildPendingIntent(context: Context, kind: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, PontoReminderReceiver::class.java).apply {
            putExtra(EXTRA_KIND, kind)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
