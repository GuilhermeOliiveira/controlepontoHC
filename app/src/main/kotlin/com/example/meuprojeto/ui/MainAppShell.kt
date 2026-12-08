package com.example.meuprojeto.ui

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.meuprojeto.BuildConfig
import com.example.meuprojeto.data.CpfUtils
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.TurnstileImportPreview
import com.example.meuprojeto.data.XlsxImportPreview
import com.example.meuprojeto.notifications.PontoReminderScheduler
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme
import com.example.meuprojeto.ui.theme.tabular
import com.example.meuprojeto.updates.AppUpdateInfo
import com.example.meuprojeto.updates.AppUpdateManager
import com.example.meuprojeto.updates.AppUpdatePromptBus
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

private enum class AppTab(
    val label: String,
    val subtitle: String,
    val icon: ImageVector
) {
    PONTO("Ponto", "Registro diário", PontoIcons.Clock),
    HORAS_EXTRAS("Extras", "Banco de horas", PontoIcons.TrendingUp),
    FERIAS("Férias", "Saldo e períodos", PontoIcons.Sun),
    PERFIL("Perfil", "Conta e regras", PontoIcons.User)
}

private enum class PendingExportAction {
    DOWNLOADS,
    SAVE_AS,
    SHARE
}

/**
 * Raiz do app: exibe tela de carregamento/login/shell principal e gerencia o aviso
 * automático de nova versão assim que o usuário abre o aplicativo.
 */
@Composable
fun ControlePontoApp(
    authViewModel: AuthViewModel = viewModel(),
    pontoViewModel: PontoViewModel = viewModel()
) {
    val authState by authViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isStartingDownload by remember { mutableStateOf(false) }
    val promptRequested by AppUpdatePromptBus.requests.collectAsState()

    fun runUpdateCheck(force: Boolean, onUpToDate: (() -> Unit)? = null) {
        if (isCheckingUpdate) return
        if (!force && !AppUpdateManager.shouldAutoCheckNow()) return
        scope.launch {
            isCheckingUpdate = true
            AppUpdateManager.markAutoChecked()
            val update = AppUpdateManager.checkForUpdate(context)
            isCheckingUpdate = false
            if (update != null) {
                availableUpdate = update
                showUpdateDialog = true
                AppUpdateManager.notifyUpdateAvailable(context, update)
            } else {
                onUpToDate?.invoke()
            }
        }
    }

    fun startUpdateDownload(update: AppUpdateInfo) {
        if (isStartingDownload) return
        scope.launch {
            isStartingDownload = true
            val check = AppUpdateManager.verifyApkDownloadUrl(update.apkUrl)
            isStartingDownload = false
            check.onSuccess { resolvedUrl ->
                showUpdateDialog = false
                runCatching {
                    AppUpdateManager.startDownloadToDownloads(context, update, resolvedUrl)
                    Toast.makeText(
                        context,
                        "Baixando v${update.versionName} na pasta Downloads… O instalador abrirá automaticamente.",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        "Erro ao iniciar download: ${err.localizedMessage ?: "desconhecido"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.localizedMessage ?: "Não foi possível acessar o arquivo da atualização.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        runUpdateCheck(force = true)
    }

    LaunchedEffect(promptRequested) {
        if (promptRequested) {
            AppUpdatePromptBus.consume()
            if (availableUpdate != null) {
                showUpdateDialog = true
            } else {
                runUpdateCheck(force = true)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                AppUpdateManager.resumePendingInstallIfAllowed(context)
                runUpdateCheck(force = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (authState.status) {
            AuthGateStatus.LOADING -> {
                SessionLoadingScreen(cachedProfile = authState.profile)
            }

            AuthGateStatus.UNAUTHENTICATED -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    availableUpdate?.let { update ->
                        Box(modifier = Modifier.statusBarsPadding()) {
                            AppUpdateAvailableBanner(
                                update = update,
                                onDownloadClick = { startUpdateDownload(update) },
                                onDetailsClick = { showUpdateDialog = true }
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        AuthScreen(
                            state = authState,
                            onSignInEmail = authViewModel::signInWithEmail,
                            onSignUpEmail = authViewModel::signUpWithEmail,
                            onSignInGoogle = authViewModel::signInWithGoogle,
                            onResetPassword = authViewModel::resetPassword,
                            onResendConfirmation = authViewModel::resendConfirmation,
                            onVerifySignupCode = authViewModel::verifySignupCode,
                            onVerifyRecoveryCode = authViewModel::verifyRecoveryCode,
                            onClearFeedback = authViewModel::clearFeedback
                        )
                    }
                }
            }

            AuthGateStatus.AUTHENTICATED -> {
                LaunchedEffect(authState.profile.id) {
                    pontoViewModel.bindUser(authState.profile.id)
                }

                MainAppShell(
                    authState = authState,
                    authViewModel = authViewModel,
                    pontoViewModel = pontoViewModel,
                    availableUpdate = availableUpdate,
                    isCheckingUpdate = isCheckingUpdate,
                    onCheckForUpdates = { onUpToDate ->
                        runUpdateCheck(force = true, onUpToDate = onUpToDate)
                    },
                    onOpenUpdateDialog = { showUpdateDialog = true },
                    onStartUpdateDownload = { update -> startUpdateDownload(update) }
                )
            }
        }

        if (showUpdateDialog) {
            val update = availableUpdate
            if (update != null) {
                AlertDialog(
                    onDismissRequest = { showUpdateDialog = false },
                    shape = RoundedCornerShape(PontoDimens.RadiusXl),
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PontoIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    },
                    title = { Text("Nova versão v${update.versionName}") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Há uma nova versão do ControlePontoHC disponível para download na pasta Downloads.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (update.releaseNotes.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                ) {
                                    Text(
                                        text = update.releaseNotes,
                                        modifier = Modifier.padding(10.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "Ao terminar o download, o instalador abrirá automaticamente (autorize \"Instalar apps desconhecidos\" se o Android pedir).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = { startUpdateDownload(update) },
                            enabled = !isStartingDownload,
                            shape = RoundedCornerShape(PontoDimens.RadiusSm)
                        ) {
                            Text(if (isStartingDownload) "Verificando…" else "Baixar e instalar")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showUpdateDialog = false }) {
                            Text("Depois")
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAppShell(
    authState: AuthUiState,
    authViewModel: AuthViewModel,
    pontoViewModel: PontoViewModel,
    availableUpdate: AppUpdateInfo?,
    isCheckingUpdate: Boolean,
    onCheckForUpdates: (onUpToDate: () -> Unit) -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onStartUpdateDownload: (AppUpdateInfo) -> Unit
) {
    val pontoState by pontoViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            PontoReminderScheduler.scheduleAll(
                context,
                authState.profile.id.ifBlank { null },
                pontoState.defaults,
                pontoState.vacations.periods
            )
        }
    }

    LaunchedEffect(authState.profile.id) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !PontoReminderScheduler.wasNotificationPermissionPrompted(context)
        ) {
            PontoReminderScheduler.markNotificationPermissionPrompted(context)
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    DisposableEffect(lifecycleOwner, authState.profile.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                pontoViewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentTab by rememberSaveable { mutableStateOf(AppTab.PONTO) }
    var showExportMenu by remember { mutableStateOf(false) }
    var showFabSheet by remember { mutableStateOf(false) }
    var pendingExportAction by remember { mutableStateOf<PendingExportAction?>(null) }

    val openSpreadsheetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pontoViewModel.loadSpreadsheetFile(uri, authState.profile.cpf)
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            pontoViewModel.exportTo(
                uri = uri,
                employeeName = authState.profile.fullName,
                employeeCpf = authState.profile.cpf
            )
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Salvamento cancelado. Dica: use \"Salvar em Downloads\" para salvar direto.")
            }
        }
    }

    fun executeExport(action: PendingExportAction) {
        val fullName = authState.profile.fullName
        val cpf = authState.profile.cpf
        when (action) {
            PendingExportAction.DOWNLOADS -> {
                pontoViewModel.exportToDownloads(fullName, cpf)
            }

            PendingExportAction.SAVE_AS -> {
                runCatching {
                    saveDocumentLauncher.launch(pontoViewModel.suggestedFileName())
                }.onFailure { err ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            "Erro ao abrir seletor: ${err.localizedMessage ?: "use Salvar em Downloads"}"
                        )
                    }
                }
            }

            PendingExportAction.SHARE -> {
                scope.launch {
                    runCatching {
                        val uri = pontoViewModel.exportForShare(fullName, cpf)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newUri(
                                context.contentResolver,
                                pontoViewModel.suggestedFileName(),
                                uri
                            )
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, "Compartilhar planilha")
                        )
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(
                            "Erro ao compartilhar: ${err.localizedMessage ?: "desconhecido"}"
                        )
                    }
                }
            }
        }
    }

    fun requestExport(action: PendingExportAction) {
        if (CpfUtils.digitsOnly(authState.profile.cpf).length < 11) {
            pendingExportAction = action
        } else {
            executeExport(action)
        }
    }

    LaunchedEffect(Unit) {
        pontoViewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(authState.authenticatedBanner) {
        val banner = authState.authenticatedBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(banner)
        authViewModel.consumeAuthenticatedBanner()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PontoIcons.Clock,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column {
                            Text(
                                text = "ControlePontoHC",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentTab.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    if (currentTab == AppTab.PONTO) {
                        Box(modifier = Modifier.padding(end = 8.dp)) {
                            FilledTonalButton(
                                onClick = { showExportMenu = true },
                                modifier = Modifier.height(40.dp),
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    imageVector = PontoIcons.FileSpreadsheet,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Exportar", style = MaterialTheme.typography.labelLarge)
                            }

                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false },
                                shape = RoundedCornerShape(PontoDimens.RadiusMd)
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(PontoIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    text = { Text("Salvar em Downloads") },
                                    onClick = {
                                        showExportMenu = false
                                        requestExport(PendingExportAction.DOWNLOADS)
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(PontoIcons.FileSpreadsheet, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    text = { Text("Salvar como… (escolher pasta)") },
                                    onClick = {
                                        showExportMenu = false
                                        requestExport(PendingExportAction.SAVE_AS)
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(PontoIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    text = { Text("Compartilhar…") },
                                    onClick = {
                                        showExportMenu = false
                                        requestExport(PendingExportAction.SHARE)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        },
        floatingActionButton = {
            if (currentTab == AppTab.PONTO) {
                val extended = PontoTheme.colors
                FloatingActionButton(
                    onClick = { showFabSheet = true },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = extended.accentCta,
                    contentColor = extended.onAccentCta
                ) {
                    Icon(
                        imageVector = PontoIcons.Plus,
                        contentDescription = "Ações rápidas",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            availableUpdate?.let { update ->
                AppUpdateAvailableBanner(
                    update = update,
                    onDownloadClick = { onStartUpdateDownload(update) },
                    onDetailsClick = onOpenUpdateDialog
                )
            }

            if (pontoState.hasPendingSync) {
                PendingSyncHighlightBanner(
                    isOnline = pontoState.isOnline,
                    isSyncing = pontoState.isSyncing,
                    pendingCount = pontoState.pendingChangesCount,
                    onPushNow = pontoViewModel::pushPendingChanges
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (currentTab) {
                    AppTab.PONTO -> PontoTabContent(
                        state = pontoState,
                        onPreviousMonth = pontoViewModel::previousMonth,
                        onNextMonth = pontoViewModel::nextMonth,
                        onJumpToday = pontoViewModel::jumpToCurrentMonth,
                        onPunchNow = pontoViewModel::punchNow,
                        onUpdateDay = pontoViewModel::updateDay,
                        onMoveHoliday = pontoViewModel::moveHoliday,
                        onFillWeekdays = pontoViewModel::fillAllWeekdaysWithDefault
                    )

                    AppTab.HORAS_EXTRAS -> HorasExtrasTabContent(
                        state = pontoState,
                        onSelectYear = pontoViewModel::selectOvertimeYear,
                        onOpenMonth = { ym ->
                            pontoViewModel.selectMonth(ym)
                            currentTab = AppTab.PONTO
                        }
                    )

                    AppTab.FERIAS -> FeriasTabContent(
                        vacations = pontoState.vacations,
                        today = pontoState.today,
                        onSavePeriod = pontoViewModel::addOrUpdateVacation,
                        onDeletePeriod = pontoViewModel::deleteVacation,
                        onUpdateAllowance = pontoViewModel::updateAnnualVacationAllowance
                    )

                    AppTab.PERFIL -> PerfilTabContent(
                        profile = authState.profile,
                        pontoState = pontoState,
                        onUpdateProfile = { name, cpf ->
                            authViewModel.updateProfile(
                                fullName = name,
                                cpf = cpf,
                                defaults = pontoState.defaults,
                                annualVacationDays = pontoState.vacations.annualAllowanceDays
                            ) { feedback ->
                                scope.launch { snackbarHostState.showSnackbar(feedback) }
                            }
                        },
                        onChangePassword = { newPass, confirmPass ->
                            authViewModel.updatePassword(newPass, confirmPass) { feedback ->
                                scope.launch { snackbarHostState.showSnackbar(feedback) }
                            }
                        },
                        onSaveDefaults = pontoViewModel::saveDefaults,
                        onRemoveHoliday = pontoViewModel::removeAutoHoliday,
                        onRestoreHoliday = pontoViewModel::restoreAutoHoliday,
                        onMoveHoliday = pontoViewModel::moveHoliday,
                        onToggleReminders = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            pontoViewModel.setRemindersEnabled(enabled)
                        },
                        isCheckingUpdate = isCheckingUpdate,
                        onCheckForUpdates = {
                            onCheckForUpdates {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        "Você já está na versão mais recente (v${BuildConfig.VERSION_NAME})."
                                    )
                                }
                            }
                        },
                        onSignOut = authViewModel::signOut
                    )
                }
            }
        }
    }

    if (showFabSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val extended = PontoTheme.colors
        ModalBottomSheet(
            onDismissRequest = { showFabSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = PontoDimens.RadiusXl, topEnd = PontoDimens.RadiusXl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = PontoDimens.SpaceXl)
                    .padding(bottom = PontoDimens.Space2xl),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Ações rápidas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .clip(RoundedCornerShape(PontoDimens.RadiusLg))
                        .clickable {
                            showFabSheet = false
                            openSpreadsheetLauncher.launch(arrayOf("*/*"))
                        },
                    shape = RoundedCornerShape(PontoDimens.RadiusLg),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PontoIcons.FileSpreadsheet,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Importar planilha de horas (.xlsx)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Preenche o mês automaticamente (aceita qualquer nome de arquivo)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .clip(RoundedCornerShape(PontoDimens.RadiusLg))
                        .clickable {
                            showFabSheet = false
                            openSpreadsheetLauncher.launch(arrayOf("*/*"))
                        },
                    shape = RoundedCornerShape(PontoDimens.RadiusLg),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(extended.accentCta),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PontoIcons.Upload,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = extended.onAccentCta
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Importar planilha da catraca (.csv)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Lê a 1ª entrada e a última saída de cada dia automaticamente",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    pontoState.xlsxImportPreview?.let { preview ->
        XlsxImportPreviewDialog(
            preview = preview,
            onDismiss = pontoViewModel::dismissXlsxImport,
            onConfirm = pontoViewModel::confirmXlsxImport
        )
    }

    pontoState.turnstileImportPreview?.let { preview ->
        TurnstileImportPreviewDialog(
            preview = preview,
            defaults = pontoState.defaults,
            onDismiss = pontoViewModel::dismissTurnstileImport,
            onConfirm = pontoViewModel::confirmTurnstileImport
        )
    }

    if (authState.requiresPasswordReset) {
        var newPassword by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        var showNewPass by remember { mutableStateOf(false) }
        var localError by remember { mutableStateOf<String?>(null) }
        val mismatch = confirmPassword.isNotEmpty() && confirmPassword != newPassword

        AlertDialog(
            onDismissRequest = authViewModel::dismissPasswordReset,
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PontoIcons.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            },
            title = { Text("Definir nova senha") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Link de recuperação validado! Escolha uma nova senha para sua conta.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    localError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = {
                            newPassword = it
                            localError = null
                        },
                        label = { Text("Nova senha (mín. 6 caracteres)") },
                        trailingIcon = {
                            IconButton(onClick = { showNewPass = !showNewPass }) {
                                Icon(
                                    imageVector = if (showNewPass) PontoIcons.EyeOff else PontoIcons.Eye,
                                    contentDescription = if (showNewPass) "Ocultar senha" else "Mostrar senha",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        visualTransformation = if (showNewPass) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            localError = null
                        },
                        label = { Text("Confirmar nova senha") },
                        visualTransformation = if (showNewPass) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = mismatch,
                        supportingText = if (mismatch) { { Text("As senhas não coincidem.") } } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        authViewModel.completePasswordReset(newPassword, confirmPassword) { err ->
                            localError = err
                        }
                    },
                    enabled = !authState.isSubmitting && newPassword.length >= 6 && newPassword == confirmPassword,
                    shape = RoundedCornerShape(PontoDimens.RadiusSm)
                ) {
                    Text("Salvar nova senha")
                }
            },
            dismissButton = {
                TextButton(onClick = authViewModel::dismissPasswordReset) {
                    Text("Agora não")
                }
            }
        )
    }

    pendingExportAction?.let { action ->
        val extended = PontoTheme.colors
        AlertDialog(
            onDismissRequest = { pendingExportAction = null },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(extended.warningContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PontoIcons.AlertTriangle,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = extended.warning
                    )
                }
            },
            title = { Text("CPF não cadastrado") },
            text = {
                Text(
                    text = "Você ainda não tem um CPF salvo no perfil. A planilha será gerada com o campo CPF em branco — lembre-se de preenchê-lo manualmente antes de enviar, ou salve seu CPF na aba Perfil para preenchimento automático.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingExportAction = null
                        executeExport(action)
                    },
                    shape = RoundedCornerShape(PontoDimens.RadiusSm)
                ) {
                    Text("Exportar mesmo assim")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            pendingExportAction = null
                            currentTab = AppTab.PERFIL
                        }
                    ) {
                        Text("Ir para Perfil")
                    }
                    TextButton(onClick = { pendingExportAction = null }) {
                        Text("Cancelar")
                    }
                }
            }
        )
    }
}

@Composable
private fun AppUpdateAvailableBanner(
    update: AppUpdateInfo,
    onDownloadClick: () -> Unit,
    onDetailsClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PontoDimens.SpaceLg, vertical = PontoDimens.SpaceXs)
            .clip(RoundedCornerShape(PontoDimens.RadiusLg))
            .clickable(onClick = onDetailsClick),
        shape = RoundedCornerShape(PontoDimens.RadiusLg),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = PontoIcons.Download,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Atualização v${update.versionName} disponível",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Toque para baixar na pasta Downloads e instalar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onDownloadClick,
                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                shape = RoundedCornerShape(PontoDimens.RadiusSm),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Atualizar",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun XlsxImportPreviewDialog(
    preview: XlsxImportPreview,
    onDismiss: () -> Unit,
    onConfirm: (overwriteExisting: Boolean) -> Unit
) {
    val extended = PontoTheme.colors
    var overwriteExisting by remember { mutableStateOf(true) }

    val monthsSummaryText = remember(preview) {
        preview.months.joinToString(", ") { "%02d/%04d".format(it.month, it.year) }
    }
    val sampleDays = remember(preview) {
        preview.months.flatMap { m -> m.days.map { d -> Triple(m.month, m.year, d) } }.take(6)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PontoDimens.RadiusXl),
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PontoIcons.FileSpreadsheet,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        },
        title = { Text("Importar planilha de horas (.xlsx)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = preview.fileName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${preview.totalDaysCount} dia(s) · ${preview.months.size} mês(es)",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Meses: $monthsSummaryText",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${preview.workedDaysCount} dia(s) com batida · ${preview.excusedOrHolidayCount} abono/feriado",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    sampleDays.forEach { (month, _, day) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "%02d/%02d".format(day.day, month),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (day.entrada != null || day.saida != null) {
                                    "${day.entrada ?: "--:--"} → ${day.saida ?: "--:--"}"
                                } else {
                                    day.observacao.ifBlank { day.type.label }
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (preview.totalDaysCount > 6) {
                        Text(
                            text = "+ ${preview.totalDaysCount - 6} dia(s) adicionais",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(PontoDimens.RadiusSm))
                        .clickable { overwriteExisting = !overwriteExisting }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = overwriteExisting,
                        onCheckedChange = { overwriteExisting = it }
                    )
                    Text(
                        text = "Sobrescrever dias já preenchidos",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(overwriteExisting) },
                shape = RoundedCornerShape(PontoDimens.RadiusSm)
            ) {
                Text("Importar ${preview.totalDaysCount} dias")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun TurnstileImportPreviewDialog(
    preview: TurnstileImportPreview,
    defaults: DefaultTimes,
    onDismiss: () -> Unit,
    onConfirm: (includeDefaultLunch: Boolean, overwriteExisting: Boolean) -> Unit
) {
    val extended = PontoTheme.colors
    var includeDefaultLunch by remember { mutableStateOf(true) }
    var overwriteExisting by remember { mutableStateOf(true) }

    val brFmt = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
    val shortDayFmt = remember { DateTimeFormatter.ofPattern("dd/MM") }
    val startStr = preview.startDate?.format(brFmt).orEmpty()
    val endStr = preview.endDate?.format(brFmt).orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PontoDimens.RadiusXl),
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PontoIcons.Upload,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        },
        title = { Text("Importar relatório da catraca") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = preview.fileName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = RoundedCornerShape(PontoDimens.RadiusMd),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${preview.days.size} dia(s) · ${preview.affectedMonths.size} mês(es) · ${preview.totalEventsRead} leituras",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (startStr.isNotEmpty() && endStr.isNotEmpty()) {
                            Text(
                                text = "Período: $startStr a $endStr",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (preview.filteredByCpf) {
                            Text(
                                text = "Filtrado automaticamente pelo CPF do seu perfil.",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.success
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    preview.days.take(6).forEach { day ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = day.date.format(shortDayFmt),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${day.firstEntry ?: "--:--"} → ${day.lastExit ?: "--:--"}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (preview.days.size > 6) {
                        Text(
                            text = "+ ${preview.days.size - 6} dia(s) adicionais",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(PontoDimens.RadiusSm))
                        .clickable { includeDefaultLunch = !includeDefaultLunch }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = includeDefaultLunch,
                        onCheckedChange = { includeDefaultLunch = it }
                    )
                    Text(
                        text = "Incluir almoço padrão (${defaults.almocoInicio} – ${defaults.almocoFim})",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(PontoDimens.RadiusSm))
                        .clickable { overwriteExisting = !overwriteExisting }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = overwriteExisting,
                        onCheckedChange = { overwriteExisting = it }
                    )
                    Text(
                        text = "Sobrescrever dias já preenchidos",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(includeDefaultLunch, overwriteExisting) },
                shape = RoundedCornerShape(PontoDimens.RadiusSm)
            ) {
                Text("Importar ${preview.days.size} dias")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun PendingSyncHighlightBanner(
    isOnline: Boolean,
    isSyncing: Boolean,
    pendingCount: Int,
    onPushNow: () -> Unit
) {
    val extended = PontoTheme.colors
    val containerColor = if (isOnline) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        extended.warningContainer
    }
    val contentColor = if (isOnline) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        extended.onWarningContainer
    }
    val borderColor = if (isOnline) {
        extended.accentCta
    } else {
        extended.warning
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PontoDimens.SpaceLg, vertical = PontoDimens.SpaceXs),
        shape = RoundedCornerShape(PontoDimens.RadiusLg),
        color = containerColor,
        border = BorderStroke(2.dp, borderColor),
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PontoDimens.SpaceMd, vertical = PontoDimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isOnline) PontoIcons.Refresh else PontoIcons.AlertTriangle,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = contentColor
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isOnline) {
                            "Conexão disponível — enviar alterações"
                        } else {
                            "Sem internet · Salvo na memória do celular"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Text(
                        text = if (isOnline) {
                            "$pendingCount alteração(ões) salva(s) na memória do celular aguardando envio."
                        } else {
                            "$pendingCount alteração(ões) guardada(s) localmente. Quando a internet voltar, toque abaixo para enviar."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.9f)
                    )
                }
            }

            Button(
                onClick = onPushNow,
                enabled = !isSyncing,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(PontoDimens.RadiusMd),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isOnline) extended.accentCta else extended.onWarningContainer,
                    contentColor = if (isOnline) extended.onAccentCta else extended.warningContainer
                )
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = if (isOnline) extended.onAccentCta else extended.warningContainer
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Enviando alterações…",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = PontoIcons.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isOnline) "Enviar alterações agora" else "Tentar enviar agora",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
