package com.example.meuprojeto.updates

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.meuprojeto.BuildConfig
import com.example.meuprojeto.MainActivity
import com.example.meuprojeto.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String = ""
)

object AppUpdateChecker {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun parseManifest(rawJson: String): AppUpdateInfo? {
        return runCatching {
            val parsed = json.decodeFromString<AppUpdateInfo>(rawJson.trim())
            parsed.takeIf { it.versionCode > 0 && it.versionName.isNotBlank() && it.apkUrl.isNotBlank() }
        }.getOrNull()
    }

    fun isUpdateAvailable(currentVersionCode: Int, remote: AppUpdateInfo): Boolean {
        return remote.versionCode > currentVersionCode &&
            remote.apkUrl.trim().startsWith("https://", ignoreCase = true)
    }

    fun isHtmlContentType(contentType: String?): Boolean {
        return contentType?.lowercase()?.contains("text/html") == true
    }

    fun describeDownloadFailure(codeOrReason: Int): String = when (codeOrReason) {
        404 -> "Arquivo da atualização não encontrado no servidor (HTTP 404). Verifique se o ControlePontoHC.apk foi publicado no bucket público."
        401 -> "Acesso não autorizado ao arquivo de atualização (HTTP 401)."
        403 -> "Permissão negada ao baixar a atualização (HTTP 403). Verifique se o bucket do arquivo está público."
        in 500..599 -> "Erro temporário no servidor ao baixar atualização (HTTP $codeOrReason)."
        1000 -> "Erro desconhecido no gerenciador de downloads do Android (código 1000)."
        1001 -> "Erro ao gravar o APK na pasta Downloads do dispositivo (código 1001)."
        1002 -> "Resposta HTTP não tratada pelo gerenciador de downloads (código 1002)."
        1004 -> "Falha na transferência de dados durante o download do APK (código 1004)."
        1005 -> "Muitos redirecionamentos ao acessar o link da atualização (código 1005)."
        1006 -> "Espaço insuficiente no armazenamento para baixar a atualização (código 1006)."
        1007 -> "Armazenamento externo indisponível para salvar na pasta Downloads (código 1007)."
        1008 -> "Não foi possível retomar o download interrompido (código 1008)."
        1009 -> "Já existe um arquivo de instalação com o mesmo nome na pasta Downloads (código 1009)."
        in 400..499 -> "Erro HTTP $codeOrReason ao acessar o arquivo da atualização."
        else -> "Não foi possível concluir o download da atualização (código $codeOrReason)."
    }
}

object AppUpdatePromptBus {
    private val _requests = MutableStateFlow(false)
    val requests: StateFlow<Boolean> = _requests.asStateFlow()

    fun requestOpen() {
        _requests.value = true
    }

    fun consume() {
        _requests.value = false
    }
}

/**
 * Gerenciador de atualizações OTA via manifesto JSON no Firebase Hosting:
 * verifica versão nova, notifica o usuário, baixa o APK para a pasta Downloads
 * via DownloadManager e abre o instalador do sistema automaticamente.
 */
object AppUpdateManager {
    const val CHANNEL_ID = "app_updates"
    const val EXTRA_OPEN_UPDATE_PROMPT = "open_update_prompt"

    private const val PREFS_NAME = "ponto_update_prefs"
    private const val KEY_PENDING_DOWNLOAD_ID = "pending_download_id"
    private const val KEY_PENDING_DOWNLOAD_VERSION = "pending_download_version"
    private const val KEY_PENDING_INSTALL_URI = "pending_install_uri"
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version_code"
    private const val NOTIF_ID_UPDATE = 5301
    private const val NOTIF_ID_DOWNLOAD_STATUS = 5302
    private const val AUTO_CHECK_COOLDOWN_MS = 5 * 60_000L
    private const val MAX_REDIRECTS = 5

    @Volatile
    private var lastAutoCheckAtMs: Long = 0L

    fun shouldAutoCheckNow(nowMs: Long = System.currentTimeMillis()): Boolean {
        return nowMs - lastAutoCheckAtMs >= AUTO_CHECK_COOLDOWN_MS
    }

    fun markAutoChecked(nowMs: Long = System.currentTimeMillis()) {
        lastAutoCheckAtMs = nowMs
    }

    fun ensureUpdateChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Atualizações do Aplicativo",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifica quando há uma nova versão do ControlePontoHC disponível."
        }
        nm.createNotificationChannel(channel)
    }

    suspend fun checkForUpdate(
        context: Context,
        manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL
    ): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val sep = if (manifestUrl.contains('?')) '&' else '?'
            val url = URL("${manifestUrl}${sep}t=${System.currentTimeMillis()}")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                useCaches = false
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val remote = AppUpdateChecker.parseManifest(body) ?: return@withContext null
                if (AppUpdateChecker.isUpdateAvailable(BuildConfig.VERSION_CODE, remote)) {
                    remote
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun canPostNotifications(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun verifyApkDownloadUrl(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(
                IllegalArgumentException("Link de atualização inválido: exige HTTPS.")
            )
        }

        try {
            var currentUrl = URL(trimmed)
            var hops = 0
            var method = "HEAD"
            var resolved: Result<String>? = null

            while (resolved == null) {
                val conn = (currentUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    instanceFollowRedirects = false
                    useCaches = false
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty(
                        "Accept",
                        "application/vnd.android.package-archive, application/octet-stream, */*"
                    )
                    if (method == "GET") {
                        setRequestProperty("Range", "bytes=0-0")
                    }
                }

                try {
                    val code = conn.responseCode
                    if (code in setOf(301, 302, 303, 307, 308)) {
                        if (hops >= MAX_REDIRECTS) {
                            resolved = Result.failure(
                                IllegalStateException(AppUpdateChecker.describeDownloadFailure(1005))
                            )
                        } else {
                            val location = conn.getHeaderField("Location")
                            if (location == null) {
                                resolved = Result.failure(
                                    IllegalStateException("Redirecionamento sem destino ao verificar APK.")
                                )
                            } else {
                                val nextUrl = URL(currentUrl, location)
                                if (!nextUrl.protocol.equals("https", ignoreCase = true)) {
                                    resolved = Result.failure(
                                        IllegalStateException("Redirecionamento inseguro (HTTP) bloqueado.")
                                    )
                                } else {
                                    currentUrl = nextUrl
                                    hops++
                                }
                            }
                        }
                        continue
                    }

                    if ((code == 405 || code == 501) && method == "HEAD") {
                        method = "GET"
                        continue
                    }

                    resolved = when {
                        code !in 200..299 -> Result.failure(
                            IllegalStateException(AppUpdateChecker.describeDownloadFailure(code))
                        )
                        AppUpdateChecker.isHtmlContentType(conn.contentType) -> Result.failure(
                            IllegalStateException("O link da atualização retornou uma página HTML em vez do arquivo APK.")
                        )
                        else -> Result.success(currentUrl.toString())
                    }
                } finally {
                    conn.disconnect()
                }
            }
            return@withContext resolved
        } catch (err: Exception) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Falha de conexão ao verificar o APK: ${err.localizedMessage ?: "verifique sua internet."}",
                    err
                )
            )
        }
    }

    fun notifyUpdateAvailable(context: Context, info: AppUpdateInfo) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_LAST_NOTIFIED_VERSION, -1) == info.versionCode) return
        if (!canPostNotifications(context)) {
            return
        }

        ensureUpdateChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE_PROMPT, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_UPDATE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val summary = "Versão v${info.versionName} disponível. Toque para baixar e instalar."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nova atualização do ControlePontoHC")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                if (info.releaseNotes.isNotBlank()) "$summary\n${info.releaseNotes}" else summary
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_UPDATE, notification)
            prefs.edit().putInt(KEY_LAST_NOTIFIED_VERSION, info.versionCode).apply()
        }
    }

    fun startDownloadToDownloads(
        context: Context,
        info: AppUpdateInfo,
        resolvedUrl: String = info.apkUrl.trim()
    ): Long {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: error("Gerenciador de downloads indisponível no dispositivo.")
        val fileName = "ControlePontoHC-v${info.versionName}.apk"
        val request = DownloadManager.Request(Uri.parse(resolvedUrl)).apply {
            setTitle("ControlePontoHC v${info.versionName}")
            setDescription("Baixando nova versão na pasta Downloads…")
            setMimeType("application/vnd.android.package-archive")
            addRequestHeader("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        }

        val downloadId = dm.enqueue(request)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_PENDING_DOWNLOAD_ID, downloadId)
            .putString(KEY_PENDING_DOWNLOAD_VERSION, info.versionName)
            .apply()
        return downloadId
    }

    fun handleDownloadCompleted(context: Context, completedDownloadId: Long): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expectedId = prefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1L)
        if (expectedId <= 0L || completedDownloadId != expectedId) {
            return false
        }
        val versionName = prefs.getString(KEY_PENDING_DOWNLOAD_VERSION, "") ?: ""
        prefs.edit()
            .remove(KEY_PENDING_DOWNLOAD_ID)
            .remove(KEY_PENDING_DOWNLOAD_VERSION)
            .apply()

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return false
        val query = DownloadManager.Query().setFilterById(completedDownloadId)
        var status = -1
        var reason = 1000
        dm.query(query)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)
                if (statusCol >= 0) status = cursor.getInt(statusCol)
                if (reasonCol >= 0) reason = cursor.getInt(reasonCol)
            }
        }

        if (status != DownloadManager.STATUS_SUCCESSFUL) {
            notifyDownloadFailed(context, versionName, AppUpdateChecker.describeDownloadFailure(reason))
            return false
        }

        val apkUri = dm.getUriForDownloadedFile(completedDownloadId) ?: return false
        notifyDownloadReadyToInstall(context, versionName, apkUri)
        return launchApkInstaller(context, apkUri)
    }

    private fun notifyDownloadFailed(context: Context, versionName: String, message: String) {
        if (!canPostNotifications(context)) return
        ensureUpdateChannel(context)
        val title = if (versionName.isNotBlank()) {
            "Falha ao baixar atualização v$versionName"
        } else {
            "Falha ao baixar atualização"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_DOWNLOAD_STATUS, notification)
        }
    }

    private fun notifyDownloadReadyToInstall(context: Context, versionName: String, apkUri: Uri) {
        if (!canPostNotifications(context)) return
        ensureUpdateChannel(context)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_DOWNLOAD_STATUS,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val label = if (versionName.isNotBlank()) "v$versionName " else ""
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Atualização ${label}pronta para instalar")
            .setContentText("Toque aqui para abrir o instalador do ControlePontoHC.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_DOWNLOAD_STATUS, notification)
        }
    }

    fun launchApkInstaller(context: Context, apkUri: Uri): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            prefs.edit().putString(KEY_PENDING_INSTALL_URI, apkUri.toString()).apply()
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(settingsIntent) }
            return false
        }

        prefs.edit().remove(KEY_PENDING_INSTALL_URI).apply()
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }

    fun resumePendingInstallIfAllowed(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawUri = prefs.getString(KEY_PENDING_INSTALL_URI, null) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return false
        }
        val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return false
        return launchApkInstaller(context, uri)
    }
}
