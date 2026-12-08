package com.example.meuprojeto.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.meuprojeto.BuildConfig
import com.example.meuprojeto.data.BrazilSpHolidays
import com.example.meuprojeto.data.CpfUtils
import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.DefaultTimes
import com.example.meuprojeto.data.TimeUtils
import com.example.meuprojeto.data.UserProfile
import com.example.meuprojeto.notifications.PontoReminderScheduler
import com.example.meuprojeto.ui.icons.PontoIcons
import com.example.meuprojeto.ui.theme.PontoDimens
import com.example.meuprojeto.ui.theme.PontoTheme
import com.example.meuprojeto.ui.theme.tabular
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private data class EditableHolidayItem(
    val date: LocalDate,
    val name: String,
    val scopeLabel: String,
    val isAutomatic: Boolean,
    val isRemoved: Boolean
)

/**
 * Aba "Perfil": exibe e permite editar nome/CPF do usuário autenticado,
 * configurar jornada padrão, gerenciar feriados BR/SP (remover/restaurar/mudar data),
 * acompanhar sincronização em tempo real e encerrar sessão.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerfilTabContent(
    profile: UserProfile,
    pontoState: PontoUiState,
    onUpdateProfile: (fullName: String, cpf: String) -> Unit,
    onChangePassword: (newPassword: String, confirmPassword: String) -> Unit,
    onSaveDefaults: (DefaultTimes) -> Unit,
    onRemoveHoliday: (LocalDate) -> Unit,
    onRestoreHoliday: (LocalDate) -> Unit,
    onMoveHoliday: (fromDate: LocalDate, toDate: LocalDate, holidayName: String) -> Unit,
    onToggleReminders: (Boolean) -> Unit = {},
    isCheckingUpdate: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val extended = PontoTheme.colors
    var fullName by remember(profile) { mutableStateOf(profile.fullName) }
    var cpfDigits by remember(profile) { mutableStateOf(CpfUtils.digitsOnly(profile.cpf)) }
    var showDefaultsDialog by remember { mutableStateOf(false) }
    var showHolidaysDialog by remember { mutableStateOf(false) }
    var movingHolidayTarget by remember { mutableStateOf<EditableHolidayItem?>(null) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val cpfError = cpfDigits.isNotEmpty() && (cpfDigits.length < 11 || !CpfUtils.isValid(cpfDigits))
    val cpfTransformation = remember { CpfVisualTransformation() }
    val dailyTarget = TimeUtils.expectedDailyDuration(pontoState.defaults)
    val holidaysYear = pontoState.selectedMonth.year

    val yearHolidays = remember(holidaysYear, pontoState.yearMonths, pontoState.month) {
        val autoList = BrazilSpHolidays.holidaysForYear(holidaysYear)
        val autoDates = autoList.map { it.date }.toSet()

        fun dayRecordAt(date: LocalDate) = when {
            date.year == pontoState.month.year && date.monthValue == pontoState.month.month ->
                pontoState.month.days.find { it.day == date.dayOfMonth }
            date.year == pontoState.selectedOvertimeYear ->
                pontoState.yearMonths[date.monthValue]?.days?.find { it.day == date.dayOfMonth }
            else -> null
        }

        val items = mutableListOf<EditableHolidayItem>()
        for (h in autoList) {
            val rec = dayRecordAt(h.date)
            val removed = rec?.ignoreAutoHoliday == true && rec.type == DayType.NORMAL
            val customName = rec?.observacao?.trim().orEmpty().ifBlank { h.name }
            items += EditableHolidayItem(
                date = h.date,
                name = if (removed) h.name else customName,
                scopeLabel = h.scope.label,
                isAutomatic = true,
                isRemoved = removed
            )
        }

        val monthsSource = if (holidaysYear == pontoState.selectedOvertimeYear) {
            pontoState.yearMonths
        } else {
            mapOf(pontoState.month.month to pontoState.month)
        }
        for ((mNum, mRec) in monthsSource) {
            for (d in mRec.days) {
                if (d.type == DayType.FERIADO) {
                    val date = LocalDate.of(holidaysYear, mNum, d.day)
                    if (date !in autoDates) {
                        items += EditableHolidayItem(
                            date = date,
                            name = d.observacao.trim().ifBlank { "Feriado personalizado" },
                            scopeLabel = "Personalizado",
                            isAutomatic = false,
                            isRemoved = false
                        )
                    }
                }
            }
        }

        items.sortedBy { it.date }
    }
    val activeHolidaysCount = yearHolidays.count { !it.isRemoved }

    val heroGradient = Brush.linearGradient(
        colors = listOf(extended.heroGradientStart, extended.heroGradientMid, extended.heroGradientEnd)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PontoDimens.SpaceLg,
            end = PontoDimens.SpaceLg,
            top = PontoDimens.SpaceSm,
            bottom = PontoDimens.Space2xl
        ),
        verticalArrangement = Arrangement.spacedBy(PontoDimens.SpaceMd)
    ) {
        // Profile Header Card
        item(key = "profile_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PontoDimens.RadiusXl))
                    .background(heroGradient)
                    .border(1.dp, extended.heroGlassBorder, RoundedCornerShape(PontoDimens.RadiusXl))
                    .padding(PontoDimens.SpaceXl)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(extended.heroGlassSurface)
                            .border(2.dp, extended.heroGlassBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.initials,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = extended.onHero
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = profile.fullName.ifBlank { "Usuário ControlePontoHC" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = extended.onHero
                        )
                        if (profile.email.isNotBlank()) {
                            Text(
                                text = profile.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.onHeroMuted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extended.heroGlassSurface,
                            border = BorderStroke(1.dp, extended.heroGlassBorder)
                        ) {
                            Text(
                                text = if (profile.provider.equals("google", ignoreCase = true)) {
                                    "Conta Google"
                                } else {
                                    "E-mail e Senha"
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.onHero
                            )
                        }
                    }
                }
            }
        }

        // Personal Information Form Card
        item(key = "personal_info") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusLg),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(PontoDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Dados cadastrais",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Nome completo") },
                        leadingIcon = {
                            Icon(PontoIcons.User, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
                    )

                    OutlinedTextField(
                        value = cpfDigits,
                        onValueChange = { cpfDigits = CpfUtils.digitsOnly(it) },
                        label = { Text("CPF") },
                        placeholder = { Text("000.000.000-00") },
                        visualTransformation = cpfTransformation,
                        leadingIcon = {
                            Icon(PontoIcons.IdCard, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        isError = cpfError,
                        supportingText = if (cpfError) {
                            { Text("Informe um CPF válido com 11 dígitos.") }
                        } else {
                            null
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )

                    Button(
                        onClick = { onUpdateProfile(fullName, cpfDigits) },
                        enabled = fullName.trim().length >= 3 && !cpfError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd)
                    ) {
                        Icon(PontoIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Salvar dados do perfil")
                    }
                }
            }
        }

        // Work Rules & Holidays Card
        item(key = "work_rules") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusLg),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(PontoDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Jornada e regras",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    RuleRow("Horário padrão", "${pontoState.defaults.entrada}–${pontoState.defaults.almocoInicio} / ${pontoState.defaults.almocoFim}–${pontoState.defaults.saida}")
                    RuleRow("Meta diária esperada", TimeUtils.formatDuration(dailyTarget))
                    RuleRow("Limite máximo diário", "10:00 (regra obrigatória)")
                    RuleRow("Feriados ativos ($holidaysYear)", "$activeHolidaysCount datas (Brasil + SP)")

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showDefaultsDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(PontoDimens.RadiusMd)
                        ) {
                            Icon(PontoIcons.Sliders, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Horários")
                        }
                        OutlinedButton(
                            onClick = { showHolidaysDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(PontoDimens.RadiusMd)
                        ) {
                            Icon(PontoIcons.Calendar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ver feriados")
                        }
                    }
                }
            }
        }

        // Notifications & App Updates Card
        item(key = "notifications_and_updates") {
            val entradaRem = remember(pontoState.defaults.entrada) {
                PontoReminderScheduler.computeReminderTime(pontoState.defaults.entrada)?.let {
                    "%02d:%02d".format(it.hour, it.minute)
                } ?: pontoState.defaults.entrada
            }
            val saidaRem = remember(pontoState.defaults.saida) {
                PontoReminderScheduler.computeReminderTime(pontoState.defaults.saida)?.let {
                    "%02d:%02d".format(it.hour, it.minute)
                } ?: pontoState.defaults.saida
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusLg),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(PontoDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Notificações e atualizações",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Lembrete de ponto (5 min antes)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Notifica às $entradaRem (entrada) e $saidaRem (saída) em dias úteis",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = pontoState.remindersEnabled,
                            onCheckedChange = onToggleReminders
                        )
                    }

                    HorizontalDivider(color = extended.cardBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Versão instalada",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            enabled = !isCheckingUpdate,
                            shape = RoundedCornerShape(PontoDimens.RadiusMd)
                        ) {
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Verificando…")
                            } else {
                                Icon(PontoIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verificar atualização")
                            }
                        }
                    }
                }
            }
        }

        // Real-Time Cloud Info & Account Actions Card
        item(key = "account_actions") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PontoDimens.RadiusLg),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(PontoDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Conta",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedButton(
                        onClick = { showChangePasswordDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd)
                    ) {
                        Icon(PontoIcons.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Alterar senha")
                    }

                    OutlinedButton(
                        onClick = { showSignOutConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Icon(PontoIcons.LogOut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sair da conta")
                    }
                }
            }
        }
    }

    if (showDefaultsDialog) {
        DefaultsEditorDialog(
            initial = pontoState.defaults,
            onDismiss = { showDefaultsDialog = false },
            onSave = { newDefaults ->
                onSaveDefaults(newDefaults)
                showDefaultsDialog = false
            }
        )
    }

    if (showHolidaysDialog) {
        AlertDialog(
            onDismissRequest = { showHolidaysDialog = false },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            title = { Text("Feriados Brasil / SP ($holidaysYear)") },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(yearHolidays, key = { "${it.date}_${it.isAutomatic}" }) { holiday ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = holiday.date.format(brDateFormatter),
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = if (holiday.isRemoved) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                                Text(
                                    text = if (holiday.isRemoved) "${holiday.scopeLabel} · Removido" else holiday.scopeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (holiday.isRemoved) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Text(
                                text = holiday.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (holiday.isRemoved) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (holiday.isRemoved) {
                                    TextButton(onClick = { onRestoreHoliday(holiday.date) }) {
                                        Text("Restaurar")
                                    }
                                } else {
                                    TextButton(onClick = { movingHolidayTarget = holiday }) {
                                        Text("Mudar data")
                                    }
                                    TextButton(
                                        onClick = { onRemoveHoliday(holiday.date) },
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        )
                                    ) {
                                        Text("Remover")
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showHolidaysDialog = false }) { Text("Fechar") }
            }
        )
    }

    movingHolidayTarget?.let { target ->
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = target.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { movingHolidayTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val pickedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onMoveHoliday(target.date, pickedDate, target.name)
                    }
                    movingHolidayTarget = null
                }) {
                    Text("Mover")
                }
            },
            dismissButton = {
                TextButton(onClick = { movingHolidayTarget = null }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showChangePasswordDialog) {
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        val mismatch = confirmPass.isNotEmpty() && newPass != confirmPass
        AlertDialog(
            onDismissRequest = { showChangePasswordDialog = false },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            title = { Text("Alterar senha") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("Nova senha (mín. 6 caracteres)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PontoDimens.RadiusMd),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("Confirmar nova senha") },
                        visualTransformation = PasswordVisualTransformation(),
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
                        showChangePasswordDialog = false
                        onChangePassword(newPass, confirmPass)
                    },
                    enabled = newPass.length >= 6 && newPass == confirmPass
                ) {
                    Text("Atualizar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePasswordDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            shape = RoundedCornerShape(PontoDimens.RadiusXl),
            title = { Text("Sair da conta") },
            text = { Text("Tem certeza de que deseja encerrar sua sessão no ControlePontoHC?") },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Sair")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun RuleRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabular(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
